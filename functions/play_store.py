"""Firestore adapter for the private Play purchase ledger."""
from firebase_admin import firestore


class PlayStore:
    def __init__(self, db):
        self.db = db
        self.ledger = db.collection("playReceipts")

    def get(self, key):
        return self.ledger.document(key).get().to_dict()

    def for_user(self, owner):
        return [row.to_dict() for row in self.ledger.where(filter=firestore.FieldFilter("owner", "==", owner)).stream()]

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
            if existing.get("claim") == order:
                updated["acknowledged"] |= existing.get("acknowledged", False)
            tx.set(ref, updated)
            if old.get("owner") == record["owner"]:
                tx.update(previous, {"superseded": True})
            return updated

        return update(self.db.transaction())

    def acknowledge(self, key, claim):
        ref = self.ledger.document(key)

        @firestore.transactional
        def mark(tx):
            old = ref.get(transaction=tx).to_dict() or {}
            if old and old.get("claim") == claim:
                tx.update(ref, {"acknowledged": True})

        mark(self.db.transaction())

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
