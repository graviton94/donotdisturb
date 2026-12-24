"""Is the growth a ranked run was played with possible? The phone sends the build; the replay proves the moves, not the years.

One record per player, growthLog/{uid}: the growth score of each day with a ranked run. It is compared with the climbs of
simulated accounts, day by day: whoever stands at a score cannot be higher n days later than any of those accounts was n days
after leaving that same score, plus a margin. Slow starters who catch up fast are in the table too, which a single fastest
curve would miss. Every entry counts, not only the last, so the margin is given once and not once a day. The first record may
be anything a player could have reached since the game opened: somebody who played as a guest for a month is fine.

A run above that is not refused and nobody is banned. The player keeps the score, the board does not show it, and the owner
finds it in growthReview/{uid}. Writing `cleared: true` into growthLog/{uid} lets the player's next run through and starts
the record from there.

GROWTH_GUARD: "watch" (default) only records and lists, "hold" also keeps such runs off the board, "off" does nothing.
"""
from bisect import bisect_right
from datetime import date, datetime, timezone
from itertools import accumulate
import json
import os
from pathlib import Path

DAY_MS = 86_400_000
MARGIN_TIME = 1.25             # a player may be this much faster than every measured account
MARGIN_POINTS = 1_000          # and ten times (1000 points) richer
KEEP = 60                      # entries in a record

_MEASURED = json.loads(Path(__file__).with_name("growth_limits.json").read_text(encoding="utf-8"))
LIMITS = _MEASURED["curves"]   # one list per account: the highest score up to each day, from day 0
OPENED = _MEASURED["opened"] and (date.fromisoformat(_MEASURED["opened"]) - date(1970, 1, 1)).days


def mode():
    return os.environ.get("GROWTH_GUARD", "watch")


def most_after(power, days, curves):
    """Highest score [days] after having [power]: the best any measured account did from about there. The margin counts at
    both ends, or a player just below the score where an account had stood still would be measured by the days before."""
    pace = max((c[-1] - c[-15]) / 14 if len(c) > 15 else (c[-1] - c[0]) / max(1, len(c) - 1) for c in curves)
    most = power
    for curve in curves:
        last = len(curve) - 1
        at = bisect_right(curve, power + MARGIN_POINTS) - 1   # the last day this account was no higher
        end = max(0, at) + days * MARGIN_TIME
        n = int(end)
        if n < last:
            top = curve[n] + (curve[n + 1] - curve[n]) * (end - n)
        else:   # past the measured days the fastest late pace goes on
            top = max(curve[-1], power) + (end - max(last, at)) * pace
        most = max(most, top)
    return most + MARGIN_POINTS


def judge(record, power, now_ms, curves=None, opened=None):
    """(the new record or None when nothing changes, how high this player can be now or None when it is not above it)."""
    curves = LIMITS if curves is None else curves
    opened = OPENED if opened is None else opened
    now = now_ms / DAY_MS
    today = int(now)
    if record.get("cleared"):   # the owner looked at it: what the player has now is where the record starts again
        return {"points": [{"day": today - 1, "power": power}]}, None
    points = list(record.get("points", []))
    earlier = [p for p in points if p["day"] < today]
    if curves:
        best = accumulate((p["power"] for p in earlier), max)
        known = [(old, p["day"]) for old, p in zip(best, earlier)] or ([(0, opened)] if opened else [])
        most = min((most_after(old, max(0, now - day), curves) for old, day in known), default=power)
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
