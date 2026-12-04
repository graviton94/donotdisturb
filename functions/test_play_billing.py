import unittest

from play_billing import Billing, PACKAGE, Publisher, PublisherError, ReceiptError, account_key, digest


class FakePlay:
    def __init__(self):
        self.records = {}
        self.acks = []
        self.consumes = []

    def get(self, sku, token):
        return self.records[token]

    def acknowledge(self, receipt, token):
        self.acks.append(token)
        self.records[token]["acknowledgementState"] = (
            "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED" if receipt.subscription else 1
        )

    def consume(self, sku, token):
        self.consumes.append(token)
        self.records[token]["consumptionState"] = 1


class MemoryStore:
    def __init__(self):
        self.rows = {}

    def get(self, key):
        return self.rows.get(key)

    def for_user(self, uid):
        return [r for r in self.rows.values() if r.get("owner") == uid]

    def upsert(self, key, record, replaced):
        old = self.rows.get(key, {})
        updated = {**old, **record, "voided": old.get("voidAll", False)
                   or record.get("claim") in old.get("voidOrders", ())}
        self.rows[key] = updated
        if replaced:
            self.rows[replaced]["superseded"] = True
        return updated

    def acknowledge(self, key, claim):
        self.rows[key]["acknowledged"] = True

    def expire(self, key, now):
        self.rows[key].update(state="EXPIRED", renew=False, observed=now)

    def void(self, key, order, subscription):
        old = self.rows.setdefault(key, {})
        if order and subscription:
            old.setdefault("voidOrders", []).append("play-order:" + order)
        old["voidAll"] = old.get("voidAll", False) or not subscription
        old["voided"] = old["voidAll"] or old.get("claim") in old.get("voidOrders", ())


class BillingTest(unittest.TestCase):
    def setUp(self):
        self.store, self.play = MemoryStore(), FakePlay()
        self.service = Billing(self.play, self.store, clock=lambda: 1_000)
        self.play.records["token"] = dict(purchaseState=0, orderId="test-order",
                                           obfuscatedExternalAccountId=account_key("owner"))

    def sync(self, sku="data_100", token="token"):
        return self.service.sync(sku, token, "owner")

    def subscription(self, state="ACTIVE", order="renewal", token="token", sku="pass_monthly", **fields):
        self.play.records[token] = {
            "subscriptionState": "SUBSCRIPTION_STATE_" + state,
            "externalAccountIdentifiers": {"obfuscatedExternalAccountId": account_key("owner")},
            "lineItems": [{"productId": sku, "expiryTime": "1970-01-02T00:00:00.123Z",
                           "latestSuccessfulOrderId": order,
                           "autoRenewingPlan": {"autoRenewEnabled": state != "CANCELED"}}],
            **fields,
        }

    def test_delivery_is_durable_before_consumption(self):
        first = self.sync()
        self.assertEqual(first, self.sync())
        self.assertEqual(["token"], self.play.acks)
        self.assertEqual(account_key("owner"), self.store.get(digest("token"))["owner"])
        self.assertFalse(self.play.consumes)
        claim = first["grant"]["claimId"]
        self.service.delivered("data_100", "token", "owner", claim)
        self.service.delivered("data_100", "token", "owner", claim)
        self.assertEqual(["token"], self.play.consumes)

    def test_pending_and_wrong_account_cannot_grant(self):
        self.play.records["token"]["purchaseState"] = 2
        self.assertIsNone(self.sync()["grant"])
        with self.assertRaises(ReceiptError):
            self.service.sync("data_100", "token", "other")
        self.assertFalse(self.play.acks)

    def test_malformed_and_already_consumed(self):
        with self.assertRaises(ReceiptError):
            self.sync(sku=[], token="token")
        with self.assertRaises(ReceiptError):
            self.sync(token="../bad")
        self.play.records["token"]["consumptionState"] = 1
        self.assertIsNone(self.sync()["grant"])

    def test_precise_expiry_cancel_and_grace(self):
        for state in ("ACTIVE", "IN_GRACE_PERIOD", "CANCELED"):
            self.subscription(state)
            sub = self.sync("pass_monthly")["subscription"]
            self.assertEqual(86_400_123, sub["expiresAtMs"])
            self.assertEqual(state != "CANCELED", sub["autoRenewing"])
        for state in ("ON_HOLD", "PAUSED", "EXPIRED", "PENDING"):
            self.subscription(state)
            self.assertIsNone(self.sync("pass_monthly")["subscription"])
            self.assertEqual(state, self.service.status("owner")["subscriptionStatus"]["state"])

    def test_renewal_and_replacement(self):
        self.subscription(order="initial")
        first = self.sync("pass_monthly")["subscription"]
        self.subscription(order="next")
        self.assertNotEqual(first["claimId"], self.sync("pass_monthly")["subscription"]["claimId"])
        self.subscription(token="other", sku="pass_turbo", linkedPurchaseToken="token")
        self.assertEqual("pass_turbo", self.sync("pass_turbo", "other")["subscription"]["productId"])
        self.assertTrue(self.store.get(digest("token"))["superseded"])

    def test_old_renewal_refund_does_not_revoke_new_renewal(self):
        self.subscription()
        self.sync("pass_monthly")
        self.service.void("token", "old-order", True)
        self.assertIsNotNone(self.service.status("owner")["subscription"])
        self.service.void("token", "renewal", True)
        self.assertIsNone(self.service.status("owner")["subscription"])

    def test_refund_before_verify_never_grants(self):
        self.service.void("token", "test-order")
        self.assertIsNone(self.sync()["grant"])
        self.assertFalse(self.play.acks)

    def test_rtdn_checks_package_and_ignores_unbound_purchases(self):
        self.service.notification({"packageName": "other", "oneTimeProductNotification": {"sku": "data_100",
                                                                                          "purchaseToken": "token"}})
        self.service.notification({"packageName": PACKAGE, "oneTimeProductNotification": {"sku": "data_100",
                                                                                           "purchaseToken": "token"}})
        self.assertFalse(self.play.acks)
        self.sync()
        self.play.records["token"]["purchaseState"] = 1
        self.service.notification({"packageName": PACKAGE, "oneTimeProductNotification": {"sku": "data_100",
                                                                                           "purchaseToken": "token"}})
        self.assertIsNone(self.sync()["grant"])

    def test_acknowledgement_failure_is_retryable(self):
        acknowledge = self.play.acknowledge
        self.play.acknowledge = lambda *args: (_ for _ in ()).throw(PublisherError(503))
        with self.assertRaises(PublisherError):
            self.sync()
        self.assertTrue(self.store.get(digest("token"))["grant"])
        self.play.acknowledge = acknowledge
        self.assertIsNotNone(self.sync()["grant"])

    def test_test_order_requires_explicit_opt_in(self):
        self.play.records["token"]["purchaseType"] = 0
        with self.assertRaises(ReceiptError):
            self.sync()

    def test_voided_pagination(self):
        class HTTP:
            def request(self, method, url, **kw):
                params = kw["params"]

                class Result:
                    status_code, content = 200, b"{}"

                    def json(self):
                        return ({"voidedPurchases": [{"purchaseToken": "second"}]} if params.get("token")
                                else {"voidedPurchases": [{"purchaseToken": "first"}],
                                      "tokenPagination": {"nextPageToken": "next"}})

                return Result()

        self.assertEqual(["first", "second"], [p["purchaseToken"] for p in Publisher(HTTP()).voided(0, 1)])
