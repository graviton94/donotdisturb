"""The rules of social.py on plain dicts. What the callable does to Firestore is in test_main.py."""
import unittest

import social as f

DAY = 20_800


def two(n=2):
    return [f.new_player(c * 8, DAY) for c in "ABCDEFGHJKLMNPQRSTUVWXYZ"[:n]]


class SocialTest(unittest.TestCase):
    def test_names(self):
        for good in ("미루", "잠꾸러기3", "Mint99", " 고양이 "):
            self.assertEqual(good.strip(), f.clean_name(good))
        for bad in ("a", "열한글자가넘는이름입니다", "a b", "<b>x", "12345", "운영자님", "xFUCKx", "ㅋㅋㅋ", "😀😀", "ab\u200bcd", "x" * 5_000, None, 3):
            self.assertIsNone(f.clean_name(bad), str(bad)[:20])

    def test_a_name_waits_a_week_and_a_wrong_field_changes_nothing(self):
        me, = two(1)
        self.assertIsNone(f.set_profile(me, {"name": "미루", "picture": "app:tube", "frame": "lv30"}, DAY))
        self.assertEqual("name_wait", f.set_profile(me, {"name": "다른이름", "picture": "app:phone"}, DAY + 6))
        self.assertEqual("app:tube", me["picture"])
        self.assertEqual("frame", f.set_profile(me, {"name": "다른이름", "frame": "rank_first"}, DAY + 7))
        self.assertEqual("미루", me["name"])
        self.assertIsNone(f.set_profile(me, {"name": "다른이름"}, DAY + 7))
        for bad in ("http://x", "app:../x", "app:" + "x" * 30):
            self.assertEqual("picture", f.set_profile(me, {"picture": bad}, DAY))

    def test_ask_and_answer(self):
        a, b = two()
        self.assertIsNone(f.ask("ua", a, "ub", b, DAY))
        self.assertEqual({}, a["friends"])
        self.assertIsNone(f.ask("ub", b, "ua", a, DAY), "asking back is a yes")
        self.assertEqual((["B" * 8], ["A" * 8], {}, {}), (list(a["friends"]), list(b["friends"]), a["asked"], b["requests"]))
        self.assertEqual("already", f.ask("ua", a, "ub", b, DAY))
        self.assertEqual("self", f.ask("ua", a, "ua", a, DAY))
        self.assertNotIn("uid", str(f.view(a, DAY)))

    def test_a_blocked_player_learns_nothing(self):
        a, b = two()
        f.join("ua", a, "ub", b)
        f.part(b, a["code"], a, True)
        self.assertEqual(({}, {}), (a["friends"], b["friends"]))
        self.assertIsNone(f.ask("ua", a, "ub", b, DAY))
        self.assertEqual({}, b["requests"])

    def test_every_list_ends(self):
        star, *crowd = two(24)
        got = [f.ask(f"u{i}", one, "star", star, DAY) for i, one in enumerate(crowd)]
        self.assertEqual(f.REQUESTS, got.count(None))
        self.assertEqual("their_full", got[-1])
        joined = [f.join("star", star, f"u{i}", one) for i, one in enumerate(crowd)]
        self.assertEqual(f.SLOTS, joined.count(None))
        self.assertEqual("full", joined[-1])
        star["invited"] = ["x"] * 30
        self.assertEqual(f.SLOTS_MOST, f.slots(star))
        for i in range(150):
            f.part(star, f"{i:08d}", None, True)
        self.assertEqual(f.BLOCKS, len(star["blocked"]))
        self.assertTrue(all(f.spend(star, DAY) for _ in range(f.DAILY_CHANGES)))
        self.assertFalse(f.spend(star, DAY))
        self.assertTrue(f.spend(star, DAY + 1))
        f.tidy(star, DAY + f.REQUEST_DAYS)
        self.assertEqual({}, star["requests"])

    def test_batteries_once_a_day_and_never_twice(self):
        a, b = two()
        f.join("ua", a, "ub", b)
        self.assertEqual([b["code"]], f.send("ua", a, {b["code"]: b}, DAY))
        self.assertEqual([], f.send("ua", a, {b["code"]: b}, DAY))
        self.assertEqual(1, f.take(b, DAY))
        self.assertEqual(0, f.take(b, DAY))
        self.assertEqual({"day": DAY, "n": 1}, f.view(b, DAY)["taken"], "a lost answer is repeated by the next view")
        for later in range(1, 5):
            f.send("ua", a, {b["code"]: b}, DAY + later)
        self.assertEqual(1, f.take(b, DAY + 9), "one waits from each friend, not one a day")

    def test_five_a_day(self):
        star, *crowd = two(10)
        for i, one in enumerate(crowd):
            f.join("star", star, f"u{i}", one)
            f.send(f"u{i}", one, {star["code"]: star}, DAY)
        self.assertEqual((5, 0, 4), (f.take(star, DAY), f.take(star, DAY), f.take(star, DAY + 1)))
        self.assertEqual([], f.send("star", star, {"ZZZZZZZZ": crowd[0]}, DAY), "not a friend")

    def test_invitations(self):
        old, new = two()
        self.assertEqual("self", f.accept_invite("n", new, "n", new, DAY))
        self.assertIsNone(f.accept_invite("n", new, "o", old, DAY))
        self.assertIn(new["code"], old["friends"])
        self.assertEqual("invite_closed", f.accept_invite("n", new, "o", old, DAY))
        self.assertEqual("self", f.accept_invite("o", old, "n", new, DAY), "not each other")
        self.assertFalse(f.count_invite(new, old, 9))
        self.assertTrue(f.count_invite(new, old, 10))
        self.assertFalse(f.count_invite(new, old, 10))
        self.assertEqual((1, f.SLOTS + 1), (len(old["invited"]), f.slots(old)))
        late = f.new_player("CCCCCCCC", DAY - f.INVITE_DAYS)
        self.assertEqual("invite_closed", f.accept_invite("l", late, "o", old, DAY))

    def test_three_reports_hide_a_name_until_it_changes(self):
        me, = two(1)
        f.set_profile(me, {"name": "이상한이름"}, DAY)
        self.assertTrue(f.report(me, "x"))
        self.assertFalse(f.report(me, "x"), "one player counts once")
        f.report(me, "y"), f.report(me, "z")
        self.assertEqual(("", {}), (f.card("u", me)["name"], f.badge(me)))
        self.assertEqual("name", f.set_profile(me, {"name": "이상한이름"}, DAY + 1))
        self.assertIsNone(f.set_profile(me, {"name": "좋은이름"}, DAY + 1), "no week to wait")
        self.assertEqual({"nick": "좋은이름"}, f.badge(me))


if __name__ == "__main__":
    unittest.main()
