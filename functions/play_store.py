"""Firestore adapter for the private Play purchase ledger."""
from firebase_admin import firestore


class PlayStore:
    def __init__(self, db):
        self.db = db
        self.ledger = db.collection("playReceipts")
        self.heirs = db.collection("playHeirs")   # a guest's key → the account it became

    def get(self, key):
        return self.ledger.document(key).get().to_dict()

    def for_user(self, owner):
        return [row.to_dict() for row in self._rows(owner).stream()]

    def _rows(self, owner):
        return self.ledger.where(filter=firestore.FieldFilter("owner", "==", owner))

    def upsert(self, key, record, replaced):
        ref = self.ledger.document(key)

        @firestore.transactional
        def update(tx):
            existing = ref.get(transaction=tx).to_dict() or {}
            if existing.get("owner") not in (None, record["owner"]):
                from play_billing import ReceiptError
                raise ReceiptError("account_mismatch")
            if existing.get("observed", -1) > record["observed"]:
                return existing
            previous = self.ledger.document(replaced) if replaced and replaced != key else None
            old = (previous.get(transaction=tx).to_dict() or {}) if previous else {}
            order = record.get("claim")
            voided = existing.get("voidAll", False) or order in existing.get("voidOrders", [])
            updated = {**existing, **record, "voided": voided}
            tx.set(ref, updated)
            if old and old.get("owner") in (None, record["owner"]):
                tx.update(previous, {"superseded": True})
            return updated

        return update(self.db.transaction())

    def heir(self, owner):
        return (self.heirs.document(owner).get().to_dict() or {}).get("owner")

    def move(self, old, new):
        self.heirs.document(old).set({"owner": new})
        for row in self._rows(old).stream():
            row.reference.update({"owner": new})

    def release(self, owner):
        for row in self._rows(owner).stream():
            row.reference.update({"owner": None, "free": True})
        for row in self.heirs.where(filter=firestore.FieldFilter("owner", "==", owner)).stream():
            row.reference.delete()

    def expire(self, key, now):
        ref = self.ledger.document(key)

        @firestore.transactional
        def mark(tx):
            old = ref.get(transaction=tx).to_dict() or {}
            if old and old.get("observed", -1) <= now:
                tx.update(ref, {"state": "EXPIRED", "renew": False, "observed": now})

        mark(self.db.transaction())

    def void(self, key, order, subscription):
        ref = self.ledger.document(key)

        @firestore.transactional
        def mark(tx):
            existing = ref.get(transaction=tx).to_dict() or {}
            orders = set(existing.get("voidOrders", []))
            if order and subscription:
                orders.add("play-order:" + order)
            all_voided = existing.get("voidAll", False) or not subscription
            tx.set(ref, {"voidAll": all_voided, "voidOrders": sorted(orders),
                         "voided": all_voided or existing.get("claim") in orders}, merge=True)

        mark(self.db.transaction())
