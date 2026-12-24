"""Old ranking weeks go away. After KEEP_WEEKS nobody can open them, and they still say who played."""
from datetime import timedelta

KEEP_WEEKS = 8


def old_day(today):
    """A day of the week that has just left the kept ones."""
    return today - timedelta(weeks=KEEP_WEEKS + 1)


def sweep(db, board):
    """Deletes a board with everything under it and the owners' notes that point to it. Safe to run twice."""
    ref = db.collection("weekly").document(board)
    writer, players = db.bulk_writer(), 0
    for entry in ref.collection("daily").select(["owner"]).stream():
        owner = (entry.to_dict() or {}).get("owner")
        if owner:
            writer.delete(db.collection("weeklyRankOwners").document(owner).collection("weeks").document(board))
            players += 1
    writer.close()
    db.recursive_delete(ref)
    return players


FEEDBACK_DAYS = 180


def sweep_feedback(db, now):
    """Read notes are not kept for ever. A thousand a week is far more than arrive."""
    from google.cloud.firestore_v1.base_query import FieldFilter
    writer, old = db.bulk_writer(), now - timedelta(days=FEEDBACK_DAYS)
    for note in db.collection("feedback").where(filter=FieldFilter("at", "<", old)).limit(1_000).select([]).stream():
        writer.delete(note.reference)
    writer.close()
