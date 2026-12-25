from datetime import date, timedelta
import unittest

from weekly_rank import PAGE_ROWS, accept_attempt, board_for, rank_id, rung, season_score, turn_page


class WeeklyLeagueTest(unittest.TestCase):
    def test_iso_week_boundary(self):
        self.assertEqual(board_for(date(2026, 12, 13)), "2026-W50-L1")
        self.assertEqual(board_for(date(2026, 12, 14)), "2026-W51-L1")
        self.assertEqual(board_for(date(2027, 1, 1)), "2026-W53-L1")

    def test_daily_best_and_duplicate_receipt(self):
        monday = date(2026, 12, 14)
        day = monday.toordinal()
        entries = accept_attempt({}, day, 1, 200)
        entries = accept_attempt(entries, day, 2, 450)
        self.assertIs(accept_attempt(entries, day, 1, 999), entries)
        entries = accept_attempt(entries, day + 1, 1, 300)
        entries = accept_attempt(entries, day - 1, 1, 999)
        score, days, key = season_score(entries, monday + timedelta(days=1), "0")
        self.assertEqual((score, days), (750, 2))
        self.assertTrue(key.startswith("00007502"))
        self.assertNotEqual(rank_id(board_for(monday), "fixture"), rank_id(board_for(monday + timedelta(weeks=1)), "fixture"))


class ChampionTest(unittest.TestCase):
    def test_next_board_crosses_the_year(self):
        from weekly_rank import next_board

        self.assertEqual("2026-W53-C1", next_board("2026-W52-C1"))
        self.assertEqual("2027-W01-C1", next_board("2026-W53-C1"))
        self.assertEqual(board_for(date(2027, 1, 4)), next_board(board_for(date(2026, 12, 28))))

    def test_one_crown_a_league_and_none_in_a_thin_one(self):
        from weekly_rank import by_league, crowns

        rows = [(5, "a"), (5, "b"), (2, "c"), (5, "d"), (2, "e"), (0, "f"), (0, "g"), (0, "h")]
        self.assertEqual([(5, "a"), (0, "f")], crowns(by_league(rows)))
        self.assertEqual([], crowns([]))

    def test_champion_is_named_like_next_weeks_entry(self):
        from weekly_rank import champion

        got = champion("2027-W01-C1", "fixture", 5, {"points": 900, "face": "phone:3", "titleId": "x", "rankKey": "k"})
        self.assertEqual({"id": rank_id("2027-W01-C1", "fixture"), "name": "#" + rank_id("2027-W01-C1", "fixture")[:6],
                          "league": 5, "points": 900, "face": "phone:3"}, got)
        self.assertEqual((0, ""), tuple(champion("2027-W01-C1", "fixture", 5, {})[k] for k in ("points", "face")))


class RankedReceiptTest(unittest.TestCase):
    def setUp(self):
        from weekly_rank import SWIPE_LIMITS

        self.day = 1
        self.assertEqual(12, SWIPE_LIMITS[(self.day + 3) % 7])
        self.payload = {"runId": "f" * 32, "points": 20, "titleId": "",
                        "moves": [{"rowId": 2, "atMs": 30}], "build": "{}"}

    def test_two_account_attempts_per_utc_day_and_no_reopen(self):
        from weekly_rank import issue_run, open_run

        runs = issue_run({}, "a", 1, 20)
        runs = issue_run(runs, "b", 1, 21)
        self.assertIsNone(issue_run(runs, "c", 1, 22))
        runs["a"]["used"] = True
        self.assertIsNone(open_run(runs, "a", 1))
        self.assertIsNone(open_run(runs, "b", 2))
        self.assertEqual(1, issue_run(runs, "new", 2, 22)["new"]["attempt"])

    def test_elapsed_and_budget(self):
        from weekly_rank import attempt_shape, reject_run

        self.assertTrue(attempt_shape(self.payload))
        self.assertFalse(attempt_shape({**self.payload, "edition": 1}))   # a run cannot name its own rules
        self.assertIsNone(reject_run(self.payload, self.day, 40))
        self.assertEqual("timing_or_move", reject_run(self.payload, self.day, 29))
        self.assertEqual("window", reject_run(self.payload, self.day, 90_000))
        self.payload["moves"] *= 13
        self.assertEqual("swipe_budget", reject_run(self.payload, self.day, 40))

    def test_replay_checks_score_and_core_rules(self):
        from weekly_rank import replay_reason

        self.assertIsNone(replay_reason(self.payload, {"points": 20, "cap": 1000000, "swipeLimit": 12}, self.day))
        self.assertEqual("score_mismatch",
                         replay_reason(self.payload, {"points": 1000, "cap": 1000000, "swipeLimit": 12}, self.day))
        self.assertEqual("invalid_board_replay", replay_reason(self.payload, None, self.day))
        with self.assertRaises(ValueError):
            replay_reason(self.payload, {"points": 20, "cap": 1000000, "swipeLimit": 40}, self.day)

    def test_parallel_replay_runs_share_a_short_lease(self):
        from weekly_rank import checking

        self.assertFalse(checking({}, 20))
        self.assertTrue(checking({"checkingUntil": 600}, 599))
        self.assertFalse(checking({"checkingUntil": 600}, 600))

    def test_extended_range_and_decimal_order(self):
        from weekly_rank import attempt_shape, replay_reason
        self.payload["points"] = 12000
        self.assertTrue(attempt_shape(self.payload))
        self.assertIsNone(replay_reason(self.payload, {"points":12000, "cap":1000000, "swipeLimit":12}, self.day))
        self.assertFalse(attempt_shape(dict(self.payload, points=1000001)))
        day = date(2026, 12, 14)
        def key(n):
            return season_score(accept_attempt({}, day.toordinal(), 1, n), day, "0")[2]
        self.assertGreater(key(12000), key(9999))


class CloseTest(unittest.TestCase):
    def test_no_new_ranked_run_in_the_last_hour_of_the_week(self):
        import re
        from pathlib import Path
        from weekly_rank import CHALLENGE_MS, CONTEST_MS, RANK_CLOSE_MS, SUBMISSION_GRACE_MS, rank_closed

        monday = (date(2026, 12, 28) - date(1970, 1, 1)).days * 86_400_000
        self.assertFalse(rank_closed(monday - RANK_CLOSE_MS - 1))
        self.assertTrue(rank_closed(monday - RANK_CLOSE_MS))
        self.assertTrue(rank_closed(monday - 1))
        self.assertFalse(rank_closed(monday))
        self.assertFalse(rank_closed(monday - 86_400_000 - 1))   # only the week's last hour, not every midnight
        self.assertLess(max(CHALLENGE_MS, CONTEST_MS) + SUBMISSION_GRACE_MS, RANK_CLOSE_MS)   # the last run is in before the week ends
        core = Path(__file__).parent.parent / "core/src/main/kotlin/com/graviton94/notificationcleaner/core/Contest.kt"
        self.assertEqual(RANK_CLOSE_MS, int(re.search(r"CLOSE_MS = ([\d_]+)L", core.read_text(encoding="utf-8")).group(1)))


class ContestTest(unittest.TestCase):
    def setUp(self):
        self.payload = {"runId": "a" * 32, "points": 40, "titleId": "", "moves": [{"rowId": 0, "atMs": 5}, {"rowId": 3, "atMs": 9}],
                        "build": "{}"}

    def test_board_week_and_daily_runs(self):
        from weekly_rank import CONTEST_ATTEMPTS, contest_board, contest_week, issue_run

        monday = (date(2026, 12, 21) - date(1970, 1, 1)).days
        self.assertEqual("2026-W52-C1", contest_board(date(2026, 12, 21)))
        self.assertEqual(contest_week(monday), contest_week(monday + 6))
        self.assertEqual(contest_week(monday) + 1, contest_week(monday + 7))
        runs = {}
        for i in range(CONTEST_ATTEMPTS):
            runs = issue_run(runs, str(i), monday, 1, CONTEST_ATTEMPTS)
        self.assertIsNone(issue_run(runs, "x", monday, 1, CONTEST_ATTEMPTS))
        self.assertIsNotNone(issue_run(runs, "x", monday + 1, 1, CONTEST_ATTEMPTS))

    def test_shape_time_and_swipe_budget(self):
        from weekly_rank import contest_shape, reject_contest

        self.assertTrue(contest_shape(self.payload))
        self.assertFalse(contest_shape({**self.payload, "points": 1_000_001}))
        for extra in ({"extra": 1}, {"edition": 1}, {"gained": 40}):
            self.assertFalse(contest_shape({**self.payload, **extra}))
        for bad in ({"build": ""}, {"build": "x" * 48_001}, {"build": 3}):
            self.assertFalse(contest_shape({**self.payload, **bad}))
        self.assertIsNone(reject_contest(self.payload, 10))
        self.assertEqual("timing_or_move", reject_contest(self.payload, 8))
        self.assertEqual("window", reject_contest(self.payload, 300_000 + 30_000))
        self.assertEqual("swipe_budget", reject_contest({**self.payload, "moves": [{"rowId": 0, "atMs": 1}]}, 10))
        self.assertEqual("swipe_budget", reject_contest({**self.payload, "moves": [{"rowId": 2, "atMs": 1}] * 31}, 10))
        self.assertEqual("timing_or_move", reject_contest({**self.payload, "moves": self.payload["moves"][::-1]}, 10))

    def test_replay_and_order(self):
        from weekly_rank import contest_key, contest_reason

        self.assertIsNone(contest_reason(self.payload, {"points": 40, "swipeLimit": 30, "gained": 0}))
        self.assertEqual("score_mismatch", contest_reason(self.payload, {"points": 41, "swipeLimit": 30, "gained": 10}))
        self.assertEqual("invalid_board_replay", contest_reason(self.payload, None))
        for bad in ({"swipeLimit": 40}, {"gained": None}, {"gained": "10"}, {"gained": True}, {"gained": -1}, {"gained": 41}):
            with self.assertRaises(ValueError):
                contest_reason(self.payload, {"points": 40, "swipeLimit": 30, "gained": 10, **bad})
        keys = [contest_key(900, 5, "b"), contest_key(900, 9, "z"), contest_key(80, 1, "a")]
        self.assertEqual(keys, sorted(keys, reverse=True))

    def test_the_record_board_keeps_its_own_best(self):
        from weekly_rank import contest_entry

        def run(points, gained, league=2, app="phone"):
            return {"points": points, "gained": gained, "league": league, "face": f"{app}:1"}

        first, entry = contest_entry({}, run(9_000, 500), 5, "me")
        self.assertEqual({"best": 9_000, "gained": 500, "league": 2}, first)
        self.assertEqual({"points", "face", "league", "rankKey", "gained", "gainedFace", "gainedKey"}, set(entry))
        # a better swipe on a weaker deck moves the record only, a bigger game moves the score only
        kept, entry = contest_entry(first, run(8_800, 700, app="memo"), 6, "me")
        self.assertEqual({"best": 9_000, "gained": 700, "league": 2}, kept)
        self.assertEqual({"gained": 700, "gainedFace": "memo:1", "gainedKey": entry["gainedKey"]}, entry)
        kept, entry = contest_entry(kept, run(9_500, 600, league=3), 7, "me")
        self.assertEqual({"best": 9_500, "gained": 700, "league": 2}, kept)
        self.assertEqual({"points", "face", "league", "rankKey"}, set(entry))
        self.assertEqual((kept, {}), contest_entry(kept, run(9_500, 700), 8, "me"))
        self.assertNotIn("gainedKey", contest_entry({}, run(4_000, 0), 5, "me")[1])   # nothing was won by swiping

    def test_the_record_board_is_one_list_whatever_the_league(self):
        from weekly_rank import contest_entry

        def key(gained, at, league, who):
            return contest_entry({}, {"points": 5_000 * (league + 1), "gained": gained, "league": league, "face": ""}, at, who)[1]["gainedKey"]

        keys = [key(1_200, 9, 0, "a"), key(900, 5, 7, "b"), key(900, 6, 1, "c"), key(80, 1, 9, "d")]
        self.assertEqual(keys, sorted(keys, reverse=True))

    def test_face_is_three_apps_or_nothing(self):
        from weekly_rank import face

        self.assertEqual("phone:3,game_match:0", face({"face": "phone:3,game_match:0"}))
        for bad in ({}, {"face": None}, {"face": "<b>:1"}, {"face": "phone:9"}, {"face": "a:1,b:1,c:1,d:1"}, {"face": "phone:1\n"}):
            self.assertEqual("", face(bad))

    def test_leagues_rank_apart(self):
        from weekly_rank import by_league, contest_key, league_key, tier, week_league

        self.assertEqual(3, week_league(None, 3))
        self.assertEqual(3, week_league(3, 5))  # grown past it this week: moves up on Monday
        with self.assertRaises(ValueError):
            week_league(None, "3")
        keys = [league_key(5, contest_key(10, 1, "a")), league_key(4, contest_key(999_999, 1, "b"))]
        self.assertEqual(keys, sorted(keys, reverse=True))
        self.assertTrue("005:" <= keys[0] < "006:")
        self.assertEqual([("a", 5, 1, 1), ("b", 4, 1, 2), ("c", 4, 2, 2)], by_league([(5, "a"), (4, "b"), (4, "c")]))
        self.assertEqual(["top100", "first", "top10", "top100", "participant"],
                         [tier(1, 9), tier(1, 10), tier(3, 30), tier(4, 30), tier(16, 30)])

class PageTest(unittest.TestCase):
    def row(self, points, n):
        return {"points": points, "key": f"{points:07d}{n:04d}", "name": f"#{n}"}

    def test_rungs_match_the_core(self):
        self.assertEqual([0, 0, 7, 99, 100, 120, 12_000, 990_000], [rung(p) for p in (-3, 0, 7, 99, 100, 129, 12_345, 999_999)])

    def test_the_page_follows_every_change(self):
        import random
        r, best, page = random.Random(3), {}, None
        for step in range(3_000):
            who = f"p{r.randrange(200)}"
            if r.random() < .03 and who in best:
                page = turn_page(page, who, best.pop(who), None)
                continue
            points = best.get(who, -1) + 1 + int(r.expovariate(1 / 400))
            page = turn_page(page, who, best.get(who), self.row(points, step))
            best[who] = points
        self.assertEqual(len(best), page["of"])
        self.assertEqual(len(best), sum(page["steps"].values()))
        want = {}
        for points in best.values():
            want[str(rung(points))] = want.get(str(rung(points)), 0) + 1
        self.assertEqual(want, page["steps"])
        self.assertLessEqual(len(page["rows"]), PAGE_ROWS)
        leader = max(best, key=best.get)
        self.assertEqual(best[leader], max(row["points"] for row in page["rows"].values()))

    def test_the_last_one_leaves_an_empty_page(self):
        page = turn_page(turn_page(None, "a", None, self.row(5, 1)), "a", 5, None)
        self.assertEqual({"rows": {}, "steps": {}, "of": 0}, page)

