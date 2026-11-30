"""UTC league selection plus the seven-day score reducer used by the callable and settlement."""
from datetime import date, timedelta
import hashlib

L1_FROM = date(2026, 12, 14)
TITLE_IDS = frozenset({"quiet_keeper", "night_curator"})


def board_for(day: date, league=None) -> str:
    year, week, _ = day.isocalendar()
    selected = ("L1" if day >= L1_FROM else "L0") if league is None else league
    return f"{year}-W{week:02d}-{selected}"


def rank_id(board: str, uid: str) -> str:
    return hashlib.sha256(f"{board}:{uid}".encode()).hexdigest()


def accept_attempt(daily, ordinal: int, attempt: int, points: int):
    """Return updated daily bests. The first receipt for each of at most two daily attempts wins."""
    key = str(ordinal)
    record = dict(daily.get(key, {}))
    seen = dict(record.get("attempts", {}))
    receipt = str(attempt)
    if receipt in seen:
        return daily
    seen[receipt] = points
    return {**daily, key: {"attempts": seen, "best": max(seen.values())}}


def season_score(daily, day: date, pseudonym: str):
    monday = day - timedelta(days=day.weekday())
    scores = [daily[str(ordinal)]["best"] for ordinal in range(monday.toordinal(), monday.toordinal() + 7)
              if str(ordinal) in daily]
    total = sum(scores)
    vector = sorted(scores, reverse=True) + [0] * (7 - len(scores))
    key = f"{total:04d}{len(scores)}" + "".join(f"{n:04d}" for n in vector) + pseudonym
    return total, len(scores), key
