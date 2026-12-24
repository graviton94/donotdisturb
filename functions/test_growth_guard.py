import os
import types
import unittest
from contextlib import redirect_stdout
from io import StringIO
from unittest import mock

import growth_guard as g

DAY = g.DAY_MS
# made-up climbs: quick first days, then 300 points a day; and one that stands still for 20 days and then catches up in five
BEST = [2_000, 4_000, 5_500, 6_800, 8_000] + [8_000 + 300 * n for n in range(1, 80)]
LATE = [1_000 + 50 * n for n in range(20)] + [4_000, 6_500, 9_000, 11_500] + [12_000 + 200 * n for n in range(60)]
CURVES = [[0] + BEST, [0] + LATE]


class Doc:
    def __init__(self, box, path):
        self.box, self.path = box, path

    def get(self):
        return types.SimpleNamespace(to_dict=lambda: self.box.get(self.path))

    def set(self, value):
        self.box[self.path] = value

    def delete(self):
        self.box.pop(self.path, None)


class Db(dict):
    def collection(self, name):
        return types.SimpleNamespace(document=lambda key: Doc(self, f"{name}/{key}"))


class GrowthGuardTest(unittest.TestCase):
    def play(self, days, opened=20_000, record=None):
        """[(day, power)] -> the first day that is held, or None; the last record in self.record"""
        self.record = record or {}
        for day, power in days:
            new, most = g.judge(self.record, power, int(day * DAY), CURVES, opened)
            if most is not None:
                return day
            self.record = new or self.record
        return None

    def test_the_fastest_account_and_everyone_behind_it_pass(self):
        fastest = [(20_000 + n + .9, power) for n, power in enumerate(BEST)]
        self.assertIsNone(self.play(fastest))
        self.assertIsNone(self.play([(day, power // 2) for day, power in fastest]))
        self.assertIsNone(self.play([(day, power) for day, power in fastest if int(day) % 9 == 0]), "days between runs")

    def test_a_slow_starter_who_catches_up_passes(self):
        self.assertIsNone(self.play([(20_000 + n + .9, power) for n, power in enumerate(LATE)]))
        self.assertIsNone(self.play([(20_000 + n + .9, power - 300) for n, power in enumerate(LATE) if n % 3 == 0]))

    def test_a_weaker_deck_for_a_day_is_not_a_jump_later(self):
        self.assertIsNone(self.play([(20_030.5, 14_000), (20_031.5, 3_000), (20_032.5, 14_300)]))

    def test_a_guest_who_signs_in_late_passes(self):
        self.assertIsNone(self.play([(20_040.5, BEST[40]), (20_041.5, BEST[41])]))
        self.assertIsNone(self.play([(20_400.5, 60_000)], opened=0), "no opening day set: a first record is taken as it is")

    def test_a_strong_player_far_past_the_table_passes(self):
        self.assertIsNone(self.play([(20_000 + 90 + n, BEST[-1] + 300 * n) for n in range(30)], record={"points": [{"day": 20_089, "power": BEST[-1]}]}))

    def test_a_jump_is_seen(self):
        self.assertEqual(20_010.5, self.play([(20_009.5, 9_000), (20_010.5, 60_000)]))
        self.assertEqual(20_010.5, self.play([(20_009.5, 9_000), (20_010.5, 16_000)]), "smaller than the whole table, still too fast")
        self.assertEqual(20_002.5, self.play([(20_002.5, 40_000)]), "forged before the first run")

    def test_patience_gives_the_margin_once(self):
        crawl = [(20_009.5 + n, 9_000 + 3_500 * n) for n in range(30)]
        self.assertLess(self.play(crawl), 20_013)

    def test_many_runs_in_a_day_do_not_add_up(self):
        runs = [(20_010 + n / 100, 9_000 + 1_200 * n) for n in range(1, 9)]
        self.assertLess(self.play(runs, record={"points": [{"day": 20_009, "power": 9_000}]}), 20_010.05)

    def test_one_entry_a_day_and_a_bounded_record(self):
        self.play([(20_001.1, 100), (20_001.2, 90), (20_001.3, 120)])
        self.assertEqual([{"day": 20_001, "power": 120}], self.record["points"])
        self.assertEqual((None, None), g.judge(self.record, 120, int(20_001.5 * DAY), CURVES, 20_000), "nothing new: no write")
        self.play([(20_000 + n, 100 + n) for n in range(200)])
        self.assertEqual(g.KEEP, len(self.record["points"]))

    def test_the_owner_can_clear_a_player(self):
        record = {"points": [{"day": 20_001, "power": 100}], "cleared": True}
        self.assertIsNone(self.play([(20_002.1, 50_000), (20_002.2, 50_100), (20_003.2, 50_300)], record=record))

    def test_without_a_measurement_nothing_is_judged(self):
        new, most = g.judge({}, 900_000, 20_000 * DAY, [], None)
        self.assertEqual((None, 900_000), (most, new["points"][0]["power"]))

    def test_watch_lists_and_hold_holds(self):
        for mode, answer in (("watch", False), ("hold", True), ("off", False)):
            db = Db({"growthLog/u": {"points": [{"day": 20_001, "power": 100}]}})
            with mock.patch.dict(os.environ, GROWTH_GUARD=mode), mock.patch.object(g, "LIMITS", CURVES), redirect_stdout(StringIO()) as said:
                self.assertEqual(answer, g.held(db, "u", "2027-W02-C1", 90_000, 20_002 * DAY))
            self.assertEqual(mode != "off", "growthReview/u" in db)
            self.assertNotIn('"u"', said.getvalue())
            g.forget(db, "u")
            self.assertEqual({}, dict(db))

    def test_a_verifier_without_the_number_changes_nothing(self):
        self.assertFalse(g.held(Db(), "u", "b", None, 0))


if __name__ == "__main__":
    unittest.main()
