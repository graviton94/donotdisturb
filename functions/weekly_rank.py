"""UTC week boards, the seven-day score reducer and the run checks used by the callables and settlement."""
from datetime import date, timedelta
import hashlib
import re

TITLE_IDS = frozenset({"quiet_keeper", "night_curator"})


def board_for(day: date, kind="L1") -> str:
    """"L1" is the daily ladder, "C1" the weekly contest."""
    year, week, _ = day.isocalendar()
    return f"{year}-W{week:02d}-{kind}"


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


def week_league(locked, played):
    """The league of the week is set by its first accepted run (core RankLeague) and holds until Monday."""
    if type(played) is not int or not 0 <= played <= 999:
        raise ValueError("rank verifier rules differ")
    return played if locked is None else locked


def league_key(league: int, key: str) -> str:
    """Boards hold every league; the prefix keeps each one a single range of rankKey."""
    return f"{league:03d}:{key}"


def by_league(rows):
    """[(league, uid)] in falling rankKey order -> [(uid, league, rank, players)], ranked inside each league."""
    size = {}
    for league, _ in rows:
        size[league] = size.get(league, 0) + 1
    seen, out = {}, []
    for league, uid in rows:
        seen[league] = seen.get(league, 0) + 1
        out.append((uid, league, seen[league], size[league]))
    return out


def next_board(board: str) -> str:
    """The same kind of board one ISO week later: "2026-W53-C1" -> "2027-W01-C1"."""
    year, week, kind = board.split("-")
    after, number, _ = (date.fromisocalendar(int(year), int(week[1:]), 1) + timedelta(days=7)).isocalendar()
    return f"{after}-W{number:02d}-{kind}"


CROWN_PLAYERS = 3


def crowns(ranked):
    """by_league rows -> [(league, uid)] of the first places that wear the crown next week. Beating fewer than two players gives none."""
    return [(league, uid) for uid, league, rank, of in ranked if rank == 1 and of >= CROWN_PLAYERS]


def champion(board: str, uid: str, league: int, score: dict) -> dict:
    """What next week's ladder shows of a champion. The id and name are next week's pseudonym, so their new entry can be crowned too."""
    public_id = rank_id(board, uid)
    return {"id": public_id, "name": "#" + public_id[:6], "league": league, "points": score.get("points", 0), "face": score.get("face", ""),
            **{k: score[k] for k in ("nick", "picture", "frame") if score.get(k)}}


def tier(rank: int, of: int) -> str:
    """Core WeeklyTier ids. A thin league gives fewer top prizes: a win needs 10 players, top 10 is at most a tenth."""
    if rank == 1 and of >= 10:
        return "first"
    if rank <= 10 and rank * 10 <= of:
        return "top10"
    return "top100" if rank <= 100 and rank * 2 <= of else "participant"


FACE = re.compile(r"[a-z0-9_]{1,24}:[0-5](,[a-z0-9_]{1,24}:[0-5]){0,2}")


def face(result) -> str:
    """The player's three best apps with their stars, as the verifier read them from the build: "phone:3,flash:1"."""
    text = result.get("face", "")
    return text if isinstance(text, str) and FACE.fullmatch(text) else ""


def season_score(daily, day: date, pseudonym: str):
    monday = day - timedelta(days=day.weekday())
    scores = [daily[str(ordinal)]["best"] for ordinal in range(monday.toordinal(), monday.toordinal() + 7)
              if str(ordinal) in daily]
    total = sum(scores)
    vector = sorted(scores, reverse=True) + [0] * (7 - len(scores))
    key = f"{total:07d}{len(scores)}" + "".join(f"{n:07d}" for n in vector) + pseudonym
    return total, len(scores), key


CHALLENGE_MS = 60_000
SUBMISSION_GRACE_MS = 30_000
DAY_MS = 86_400_000
RANK_CLOSE_MS = 3_600_000  # mirrors core Contest.CLOSE_MS
MAX_ATTEMPTS = 2
SWIPE_LIMITS = (40, 40, 40, 40, 12, 40, 40)


def run_id_ok(run_id):
    return (isinstance(run_id, str) and len(run_id) == 32
            and all(c in "0123456789abcdef" for c in run_id))


def issue_run(runs, run_id, utc_day, now, limit=MAX_ATTEMPTS):
    count = sum(run["day"] == utc_day for run in runs.values())
    if count >= limit:
        return None
    return {**runs, run_id: {"day": utc_day, "startedAtMs": now, "attempt": count + 1, "used": False}}


def open_run(runs, run_id, utc_day):
    run = runs.get(run_id)
    return run if run and run["day"] == utc_day and not run["used"] else None


def checking(run, now):
    return run.get("checkingUntil", 0) > now


MAX_BUILD = 48_000  # core RankedBuild.MAX_BYTES


def build_ok(payload):
    """The player's own growth, checked and replayed by the core. Only its size and type are looked at here."""
    return isinstance(payload["build"], str) and 0 < len(payload["build"]) <= MAX_BUILD


# There is one set of rules, so a run has no field to name another; an extra field is refused.
RUN_FIELDS = {"runId", "points", "titleId", "moves", "build"}


def attempt_shape(payload):
    """Inspect bounded fields before looking up or disclosing attempt state."""
    return (isinstance(payload, dict) and set(payload) == RUN_FIELDS
            and run_id_ok(payload["runId"]) and build_ok(payload)
            and type(payload["points"]) is int and 0 <= payload["points"] <= 1000000
            and isinstance(payload["titleId"], str)
            and (not payload["titleId"] or payload["titleId"] in TITLE_IDS)
            and isinstance(payload["moves"], list) and 0 < len(payload["moves"]) <= max(SWIPE_LIMITS))


def reject_run(payload, day_epoch, elapsed):
    if not 0 <= elapsed < CHALLENGE_MS + SUBMISSION_GRACE_MS:
        return "window"
    if len(payload["moves"]) > SWIPE_LIMITS[(day_epoch + 3) % 7]:
        return "swipe_budget"
    last = -1
    for move in payload["moves"]:
        if (not isinstance(move, dict) or set(move) != {"rowId", "atMs"}
                or type(move["rowId"]) is not int or not 1 <= move["rowId"] <= 1_000_000
                or type(move["atMs"]) is not int or not max(0, last) <= move["atMs"] < CHALLENGE_MS
                or move["atMs"] > elapsed):
            return "timing_or_move"
        last = move["atMs"]
    return None


def replay_reason(payload, result, day_epoch):
    limit = SWIPE_LIMITS[(day_epoch + 3) % 7]
    if result is None:
        return "invalid_board_replay"
    if (type(result.get("cap")) is not int or result["cap"] != 1000000
            or result.get("swipeLimit") != limit or type(result.get("points")) is not int):
        raise ValueError("rank verifier rules differ")
    if not 0 <= result["points"] <= result["cap"] or result["points"] != payload["points"]:
        return "score_mismatch"
    return None


# ---- weekly contest: everyone plays their own deck, best run of the week counts (core Contest.kt) ----
CONTEST_MS = 300_000  # core Contest.RUN_MS
CONTEST_SWIPES = 30
CONTEST_ATTEMPTS = 3
CONTEST_MAX_POINTS = 1_000_000
CONTEST_MAX_MOVES = CONTEST_SWIPES + 20  # swipes plus fever starts (row 0)


def contest_board(day: date) -> str:
    return board_for(day, "C1")


def contest_week(day_epoch: int) -> int:
    return (day_epoch + 3) // 7


def rank_closed(now_ms: int) -> bool:
    """Both weekly ladders take no new ranked run in the last hour of the ISO week, whatever the app's clock says."""
    return contest_week((now_ms + RANK_CLOSE_MS) // DAY_MS) != contest_week(now_ms // DAY_MS)


def contest_shape(payload):
    return (isinstance(payload, dict) and set(payload) == RUN_FIELDS
            and run_id_ok(payload["runId"]) and build_ok(payload)
            and type(payload["points"]) is int and 0 <= payload["points"] <= CONTEST_MAX_POINTS
            and isinstance(payload["titleId"], str)
            and (not payload["titleId"] or payload["titleId"] in TITLE_IDS)
            and isinstance(payload["moves"], list) and 0 < len(payload["moves"]) <= CONTEST_MAX_MOVES)


def reject_contest(payload, elapsed):
    if not 0 <= elapsed < CONTEST_MS + SUBMISSION_GRACE_MS:
        return "window"
    last, swipes = 0, 0
    for move in payload["moves"]:
        if (not isinstance(move, dict) or set(move) != {"rowId", "atMs"}
                or type(move["rowId"]) is not int or not 0 <= move["rowId"] <= 1_000_000
                or type(move["atMs"]) is not int or not last <= move["atMs"] < CONTEST_MS
                or move["atMs"] > elapsed):
            return "timing_or_move"
        last = move["atMs"]
        swipes += move["rowId"] != 0
    return None if 0 < swipes <= CONTEST_SWIPES else "swipe_budget"


def contest_reason(payload, result):
    if result is None:
        return "invalid_board_replay"
    if (result.get("swipeLimit") != CONTEST_SWIPES or type(result.get("points")) is not int
            or type(result.get("gained")) is not int or not 0 <= result["gained"] <= result["points"]):
        raise ValueError("contest verifier rules differ")
    return None if result["points"] == payload["points"] else "score_mismatch"


def contest_key(points: int, at_ms: int, pseudonym: str) -> str:
    """Higher points first; on a tie, whoever reached them first."""
    return f"{points:07d}{10**13 - 1 - at_ms:013d}{pseudonym}"


def contest_entry(old, result, at_ms: int, public_id: str):
    """An accepted run against the week so far -> (private fields, public fields; empty when nothing improved).
    One public entry holds both lists: rankKey for the score inside a league, gainedKey for the record board, where
    everyone stands together by the points won by swiping. The two bests may come from different runs."""
    points, gained, shown = result["points"], result["gained"], face(result)
    best, record = old.get("best", -1), old.get("gained", 0)
    held = week_league(old.get("league"), result["league"])
    public = {}
    if points > best:
        public |= {"points": points, "face": shown, "league": held, "rankKey": league_key(held, contest_key(points, at_ms, public_id))}
    if gained > record:
        public |= {"gained": gained, "gainedFace": shown, "gainedKey": contest_key(gained, at_ms, public_id)}
    return {"best": max(points, best), "gained": max(gained, record), "league": held}, public


# ---- what a phone reads: weekly/{board}/tops/{league} and, for the contest's record board, tops/all. Nobody can list the scores.
PAGE_ROWS = 50


def rung(points: int) -> int:
    """Two leading digits (12345 -> 12000): how many stand on each rung places everyone below the listed ones (core RankPage)."""
    digits = str(max(0, points))
    return int(digits[:2] + "0" * (len(digits) - 2)) if len(digits) > 2 else int(digits)


def turn_page(page, public_id: str, before, row):
    """[public_id] moves from [before] points (None: not on this page yet) to [row] ({key, points, ...}; None: leaves)."""
    page = page or {}
    rows, steps, of = dict(page.get("rows", {})), dict(page.get("steps", {})), page.get("of", 0)

    def count(points, by):
        step = str(rung(points))
        steps[step] = steps.get(step, 0) + by
        if steps[step] <= 0:
            del steps[step]

    if before is not None:
        count(before, -1)
        of -= 1
    rows.pop(public_id, None)
    if row:
        count(row["points"], 1)
        of += 1
        rows[public_id] = row
        rows = dict(sorted(rows.items(), key=lambda r: r[1]["key"], reverse=True)[:PAGE_ROWS])
    return {"rows": rows, "steps": steps, "of": max(0, of)}
