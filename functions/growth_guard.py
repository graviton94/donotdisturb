"""Is the growth a ranked run was played with possible? The phone sends the build; the replay proves the moves, not the years.

One record per player, growthLog/{uid}: the growth score of each day with a ranked run. Growth is judged by its speed: from
every earlier entry on, nobody can climb faster than the fastest simulated account did over the same stretch, plus a margin.
Every entry counts, not only the last, so the margin is given once and not once a day. The first record may be anything a
player could have reached since the game opened: somebody who played as a guest for a month is fine.

A run above that is not refused and nobody is banned. The player keeps the score, the board does not show it, and the owner
finds it in growthReview/{uid}. Writing `cleared: true` into growthLog/{uid} lets the player's next run through and starts
the record from there.

GROWTH_GUARD: "watch" (default) only records and lists, "hold" also keeps such runs off the board, "off" does nothing.
"""
from datetime import date, datetime, timezone
import json
import os
from pathlib import Path

DAY_MS = 86_400_000
MARGIN_TIME = 1.25             # a player may be this much faster than the fastest simulated account
MARGIN_POINTS = 1_000          # and ten times (1000 points) richer
KEEP = 60                      # entries in a record

_MEASURED = json.loads(Path(__file__).with_name("growth_limits.json").read_text(encoding="utf-8"))
LIMITS = _MEASURED["best"]
OPENED = _MEASURED["opened"] and (date.fromisoformat(_MEASURED["opened"]) - date(1970, 1, 1)).days


def mode():
    return os.environ.get("GROWTH_GUARD", "watch")


def most_after(power, days, best):
    """Highest score [days] after having [power], along the fastest account's own climb."""
    at = next((n for n, top in enumerate(best) if top >= power), None)
    if at is None:   # already past the measured days: the fastest pace of the last two weeks goes on
        tail = best[-15:]
        return power + (tail[-1] - tail[0]) / max(1, len(tail) - 1) * days * MARGIN_TIME + MARGIN_POINTS
    end = at + days * MARGIN_TIME
    n = int(end)
    if n < len(best) - 1:
        top = best[n] + (best[n + 1] - best[n]) * (end - n)
    else:
        tail = best[-15:]
        top = best[-1] + (tail[-1] - tail[0]) / max(1, len(tail) - 1) * (end - len(best) + 1)
    return max(power, top) + MARGIN_POINTS


def judge(record, power, now_ms, best=None, opened=None):
    """(the new record or None when nothing changes, how high this player can be now or None when it is not above it)."""
    best = LIMITS if best is None else best
    opened = OPENED if opened is None else opened
    now = now_ms / DAY_MS
    today = int(now)
    if record.get("cleared"):   # the owner looked at it: what the player has now is where the record starts again
        return {"points": [{"day": today - 1, "power": power}]}, None
    points = list(record.get("points", []))
    earlier = [p for p in points if p["day"] < today]
    if best:
        known = [(p["power"], p["day"]) for p in earlier] or ([(0, opened)] if opened else [])
        most = min((most_after(old, max(0, now - day), best) for old, day in known), default=power)
        if power > most:
            return None, int(most)
    if earlier != points and power <= points[-1]["power"]:
        return None, None
    return {"points": (earlier + [{"day": today, "power": power}])[-KEEP:]}, None


def held(db, uid, board, power, now_ms):
    """True when this run must stay off the board. Costs one read, and one write on the first run of a day."""
    if mode() == "off" or type(power) is not int:
        return False
    log = db.collection("growthLog").document(uid)
    record, most = judge(log.get().to_dict() or {}, power, now_ms)
    if record is not None:
        log.set(record)
    if most is None:
        return False
    db.collection("growthReview").document(uid).set({
        "board": board, "power": power, "most": most, "at": datetime.fromtimestamp(now_ms / 1000, timezone.utc)})
    print(json.dumps({"severity": "WARNING", "message": "growth guard: faster than any simulated account", "board": board,
                      "power": power, "most": most}))
    return mode() == "hold"


def forget(db, uid):
    """Part of deleteAccount."""
    for name in ("growthLog", "growthReview"):
        db.collection(name).document(uid).delete()
