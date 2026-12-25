"""Google Play receipt verification and an account-bound entitlement ledger.

The server decides what was paid for and by whom. The phone saves the goods first and then closes the purchase with Play
itself (consume or acknowledge), so a purchase costs one call here and Play lists it again until it is really delivered."""
from dataclasses import dataclass
from datetime import datetime, timezone
from hashlib import sha256
import time


PACKAGE = "io.github.graviton94.donotdisturb"
SCOPE = "https://www.googleapis.com/auth/androidpublisher"
PRODUCTS = frozenset(("data_100", "data_540", "data_1200", "data_3700", "data_8600",
                      "data_16800", "starter_pack", "rookie_pass"))
PASSES = ("pass_monthly", "pass_turbo", "pass_ultra")
ACTIVE = frozenset(("ACTIVE", "IN_GRACE_PERIOD", "CANCELED"))
DAY_MS = 86_400_000


class ReceiptError(Exception):
    pass


class PublisherError(Exception):
    def __init__(self, status):
        self.status = status
        super().__init__(f"Publisher HTTP {status}")


def digest(value):
    return sha256(value.encode()).hexdigest()


def account_key(uid):
    return digest("play-account-v1:" + uid)


def publisher_path(sku, token):
    if sku in PASSES:
        return f"subscriptionsv2/tokens/{token}"
    if isinstance(sku, str) and sku in PRODUCTS:
        return f"products/{sku}/tokens/{token}"
    raise ReceiptError("unknown_product")


class Publisher:
    def __init__(self, http):
        self.http = http
        self.base = f"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{PACKAGE}/purchases/"

    def request(self, method, path, **kwargs):
        try:
            result = self.http.request(method, self.base + path, timeout=10, **kwargs)
        except OSError:
            raise PublisherError(503) from None
        if not 200 <= result.status_code < 300:
            raise PublisherError(result.status_code)
        return result.json() if result.content else {}

    def get(self, sku, token):
        return self.request("GET", publisher_path(sku, token))

    def voided(self, start, end):
        page = None
        while True:
            params = {"type": 1, "startTime": start, "endTime": end, "maxResults": 1000,
                      "includeQuantityBasedPartialRefund": True}
            if page:
                params["token"] = page
            result = self.request("GET", "voidedpurchases", params=params)
            yield from result.get("voidedPurchases", ())
            page = result.get("tokenPagination", {}).get("nextPageToken")
            if not page:
                return


@dataclass(frozen=True)
class Receipt:
    sku: str
    subscription: bool
    state: str
    expiry: int
    renew: bool
    account: str | None
    order: str | None
    linked: str | None = None
    consumed: bool = False
    test: bool = False


def millis(rfc3339):
    if not isinstance(rfc3339, str):
        return 0
    date = datetime.fromisoformat(rfc3339.replace("Z", "+00:00"))
    delta = date - datetime(1970, 1, 1, tzinfo=timezone.utc)
    return (delta.days * 86_400 + delta.seconds) * 1_000 + delta.microseconds // 1_000


def read_receipt(sku, raw):
    if isinstance(sku, str) and sku in PRODUCTS:
        if raw.get("quantity", 1) != 1 or raw.get("productId", sku) != sku:
            raise ReceiptError("product_mismatch")
        state = {0: "PURCHASED", 1: "CANCELED", 2: "PENDING"}.get(raw.get("purchaseState"), "UNKNOWN")
        return Receipt(sku, False, state, 0, False,
                       raw.get("obfuscatedExternalAccountId"), raw.get("orderId"),
                       consumed=raw.get("consumptionState") == 1, test=raw.get("purchaseType") == 0)
    items = [line for line in raw.get("lineItems", ()) if line.get("productId") in PASSES]
    if sku not in PASSES or not items:
        raise ReceiptError("product_mismatch")
    line = max(items, key=lambda item: millis(item.get("expiryTime")))
    state = raw.get("subscriptionState", "").removeprefix("SUBSCRIPTION_STATE_") or "UNKNOWN"
    return Receipt(line["productId"], True, state, millis(line.get("expiryTime")),
                   line.get("autoRenewingPlan", {}).get("autoRenewEnabled") is True,
                   raw.get("externalAccountIdentifiers", {}).get("obfuscatedExternalAccountId"),
                   line.get("latestSuccessfulOrderId") or raw.get("latestOrderId"), raw.get("linkedPurchaseToken"),
                   test="testPurchase" in raw)


def active_pass(records, now):
    candidates = [r for r in records if r.get("sku") in PASSES and not r.get("voided")
                  and not r.get("superseded") and r["state"] in ACTIVE and r["expiry"] > now]
    active = max(candidates, key=lambda r: (PASSES.index(r["sku"]), r["expiry"]), default=None)
    if active is None:
        return None
    return dict(productId=active["sku"], state=active["state"], expiresAtMs=active["expiry"],
                autoRenewing=active["renew"], claimId=active["claim"] if active["grant"] else None)


class Billing:
    def __init__(self, play, store, clock=lambda: time.time_ns() // 1_000_000, allow_test=False):
        self.play, self.store, self.clock, self.allow_test = play, store, clock, allow_test

    @staticmethod
    def valid_token(token):
        if not isinstance(token, str) or not 1 <= len(token) <= 4096 or not all(
                c.isascii() and (c.isalnum() or c in "-_.~") for c in token):
            raise ReceiptError("invalid_token")

    def sync(self, sku, token, uid=None, *, from_notice=False):
        self.valid_token(token)
        key = digest(token)
        now = self.clock()
        existing = self.store.get(key)
        owner = account_key(uid) if uid is not None else (existing or {}).get("owner")
        if owner is None:
            return None
        if existing and existing.get("owner") not in (None, owner):
            raise ReceiptError("account_mismatch")
        try:
            receipt = read_receipt(sku, self.play.get(sku, token))
        except PublisherError as error:
            if error.status == 410 and existing:
                self.store.expire(key, now)
                return self._status(owner)
            if error.status in (400, 404, 410):
                raise ReceiptError("unknown_purchase") from None
            raise
        linked = digest(receipt.linked) if receipt.linked else None
        previous = self.store.get(linked) if linked else None
        # Bound here before, set free by a deleted account, bought for this account, or by the guest who became it.
        known = any(r and (r.get("owner") == owner or r.get("free")) for r in (existing, previous))
        if not known and receipt.account != owner and not (receipt.account and self.store.heir(receipt.account) == owner):
            raise ReceiptError("account_mismatch")
        if receipt.test and not self.allow_test:
            raise ReceiptError("test_purchase_disabled")

        # On replacement Play can return a new SKU for a known subscription token.
        if not from_notice and receipt.sku != sku:
            raise ReceiptError("product_mismatch")
        eligible = (receipt.state in ACTIVE and receipt.expiry > now) if receipt.subscription else receipt.state == "PURCHASED"
        # A previously consumed legacy receipt cannot create a new grant.
        grant = eligible and bool(receipt.order) and (not receipt.consumed or bool(existing and existing.get("grant")))
        claim = ("play-order:" + digest(receipt.order)) if receipt.order else (existing or {}).get("claim")
        record = dict(owner=owner, sku=receipt.sku, state=receipt.state, expiry=receipt.expiry, renew=receipt.renew,
                      grant=grant, claim=claim, observed=now, free=False)
        saved = self.store.upsert(key, record, linked if previous and eligible else None)
        return dict(ok=True, state="VOIDED" if saved.get("voided") else saved["state"],
                    grant={"productId": saved["sku"], "claimId": saved["claim"]}
                    if not receipt.subscription and saved.get("grant") and not saved.get("voided") and saved["state"] == "PURCHASED" else None,
                    subscription=self._status(owner)["subscription"])

    def adopt(self, guest, uid):
        """A guest signed in: what the hidden account paid for, and what is still on its way, belongs to [uid] now."""
        self.store.move(account_key(guest), account_key(uid))

    def release(self, uid):
        """The account is deleted; a running pass can be bound again by whoever holds its Play token."""
        self.store.release(account_key(uid))

    def status(self, uid):
        return self._status(account_key(uid))

    def _status(self, owner):
        records = self.store.for_user(owner)
        now = self.clock()
        subscription = active_pass(records, now)
        latest = max(
            (r for r in records if r["sku"] in PASSES and not r.get("superseded")),
            key=lambda r: r["observed"], default=None,
        )
        detail = None if latest is None else dict(
            productId=latest["sku"], state="VOIDED" if latest.get("voided") else latest["state"],
            expiresAtMs=latest["expiry"], autoRenewing=latest["renew"] and not latest.get("voided"),
        )
        revoked = sorted({r["claim"] for r in records if r["sku"] in PRODUCTS and r.get("claim")
                          and (r.get("voided") or r["state"] == "CANCELED")})
        return dict(ok=True, subscription=subscription, subscriptionStatus=detail, revokedOneTimeClaims=revoked)

    def void(self, token, order=None, subscription=None):
        self.valid_token(token)
        key = digest(token)
        existing = self.store.get(key)
        if existing and (existing.get("voidAll") or order and "play-order:" + digest(order) in existing.get("voidOrders", ())):
            return   # the hourly check reads the same 29 days again
        if subscription is None and existing and existing.get("sku"):
            subscription = existing["sku"] in PASSES
        if subscription is False or order:
            # An unknown refund with an order blocks that order, even if sync has not bound the token yet.
            self.store.void(key, digest(order) if order else None, subscription is not False)
        if subscription and existing and existing.get("owner"):
            try:
                self.sync(existing["sku"], token, from_notice=True)
            except ReceiptError as error:
                if str(error) != "unknown_purchase":
                    raise

    def notification(self, data):
        if not isinstance(data, dict) or data.get("packageName") != PACKAGE:
            return
        if event := data.get("voidedPurchaseNotification"):
            self.void(event["purchaseToken"], event.get("orderId"), event.get("productType") == 1)
        elif event := data.get("subscriptionNotification"):
            self.sync(PASSES[0], event["purchaseToken"], from_notice=True)
        elif event := data.get("oneTimeProductNotification"):
            if event.get("sku") in PRODUCTS:
                self.sync(event["sku"], event["purchaseToken"], from_notice=True)
