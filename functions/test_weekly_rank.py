from datetime import date, timedelta
import unittest

from weekly_rank import accept_attempt, board_for, rank_id, season_score


class WeeklyLeagueTest(unittest.TestCase):
    def test_utc_cutover_and_iso_week_boundary(self):
        self.assertEqual(board_for(date(2026, 12, 7)), "2026-W50-L0")
        self.assertEqual(board_for(date(2026, 12, 13)), "2026-W50-L0")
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
        self.assertTrue(key.startswith("07502"))
        self.assertNotEqual(rank_id(board_for(monday), "fixture"), rank_id(board_for(monday + timedelta(weeks=1)), "fixture"))
