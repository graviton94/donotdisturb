"""Cloud save version preconditions and recovery generations."""
from hashlib import sha256

MAX_BYTES = 900_000


def revision(record):
    if not record:
        return None
    if "revision" in record:
        return record["revision"]
    value = record.get("save")
    return "legacy:" + sha256(value.encode() if isinstance(value, str) else b"").hexdigest()


def valid_write(data):
    if not isinstance(data, dict) or set(data) != {"save", "expectedRevision"}:
        return False
    raw = data["save"]
    expected = data["expectedRevision"]
    if not isinstance(raw, str) or not 0 < len(raw) < MAX_BYTES:
        return False
    try:
        fits = len(raw.encode()) < MAX_BYTES
    except UnicodeError:
        return False
    return fits and (expected is None or isinstance(expected, str) and len(expected) <= 80)


def write_choice(head, expected, raw, validated_head):
    if head and head.get("save") == raw:
        return "unchanged"
    if revision(head) != expected:
        return "conflict"
    return "retain_head" if head and validated_head else "keep_recovery"
