import types
import unittest
from contextlib import redirect_stdout
from io import StringIO

import guard


class Clock:
    now = 1_000.0

    def __call__(self):
        return self.now


RUN = {"runId": "a" * 32, "points": 5, "titleId": "", "moves": [{"rowId": 1, "atMs": 20}], "build": "{}"}


class GuardTest(unittest.TestCase):
    def setUp(self):
        self.clock = Clock()
        self.limiter = guard.Limiter(self.clock)

    def ask(self, name, data=None, uid="u", address="1.2.3.4", size=100):
        with redirect_stdout(StringIO()) as out:
            self.said = out
            return guard.refusal(name, uid, address, data, size, self.limiter)

    def test_only_login_opens_without_an_account(self):
        for name in guard.DOORS:
            code = self.ask(name, uid=None)
            self.assertEqual(code == "UNAUTHENTICATED", name != "login", name)

    def test_shapes(self):
        self.assertIsNone(self.ask("submitContest", RUN))
        self.assertIsNone(self.ask("beginContest", {}))
        self.assertIsNone(self.ask("beginContest", None))
        self.assertIsNone(self.ask("login", {"provider": "warm"}))
        self.assertIsNone(self.ask("writeCloudSave", {"save": "{}", "expectedRevision": None}))
        bad = [("beginContest", {"week": 3}), ("beginContest", "x"), ("beginContest", [1]), ("submitContest", {**RUN, "gained": 9}),
               ("submitContest", {k: v for k, v in RUN.items() if k != "build"}), ("submitContest", {**RUN, "points": True}),
               ("submitContest", {**RUN, "points": 1.5}), ("submitContest", {**RUN, "moves": [0] * 201}),
               ("submitContest", {**RUN, "build": "x" * 48_001}), ("login", {"provider": "kakao", "token": "x" * 4_097}),
               ("login", {"token": "x"}), ("verifyPlayPurchase", {"productId": "data_100"}),
               ("verifyPlayPurchase", {"productId": ["data_100"], "purchaseToken": "t"}),
               ("writeCloudSave", {"save": "x" * 900_001, "expectedRevision": None})]
        for n, (name, data) in enumerate(bad):
            self.assertEqual("INVALID_ARGUMENT", self.ask(name, data, uid=f"u{n}"), (name, str(data)[:60]))
        self.assertEqual("INVALID_ARGUMENT", self.ask("submitContest", RUN, uid="big", size=200_001))

    def test_a_loop_is_stopped_and_logged_once(self):
        door, said = guard.DOORS["beginContest"], []
        for n in range(20):
            code = self.ask("beginContest")
            self.assertEqual("RESOURCE_EXHAUSTED" if n >= door.a_minute else None, code, n)
            said.append(self.said.getvalue())
        self.assertEqual(1, sum(bool(line) for line in said))
        self.assertNotIn('"u"', "".join(said))
        self.assertIsNone(self.ask("beginContest", uid="someone else"))
        self.assertIsNone(self.ask("submitContest", RUN), "another call has its own count")
        self.clock.now += 60
        self.assertIsNone(self.ask("beginContest"))

    def test_the_hour_counts_too(self):
        door, passed = guard.DOORS["beginContest"], 0
        for _ in range(30):
            for _ in range(door.a_minute):
                passed += self.ask("beginContest") is None
            self.clock.now += 61
        self.assertEqual(door.an_hour, passed)

    def test_memory_stays_bounded(self):
        limiter = guard.Limiter(self.clock, most=100)
        for n in range(1_000):
            limiter.over(n, ((5, 60),))
        self.assertEqual(100, len(limiter.seen))

    def test_the_decorator(self):
        class HttpsError(Exception):
            pass

        codes = types.SimpleNamespace(UNAUTHENTICATED="un", INVALID_ARGUMENT="bad", RESOURCE_EXHAUSTED="often")
        https_fn = types.SimpleNamespace(HttpsError=HttpsError, FunctionsErrorCode=codes)

        @guard.guarded(https_fn, "playEntitlement")
        def playEntitlement(req):  # noqa: N802
            return "done"

        def req(uid, data=None):
            return types.SimpleNamespace(auth=uid and types.SimpleNamespace(uid=uid), data=data, raw_request=types.SimpleNamespace(
                headers={"X-Forwarded-For": "6.6.6.6, 9.9.9.9"}, content_length=20))

        self.assertEqual("playEntitlement", playEntitlement.__name__, "the deploy reads the name")
        self.assertEqual("done", playEntitlement(req("decorated")))
        with self.assertRaises(HttpsError):
            playEntitlement(req(None))
        with self.assertRaises(HttpsError):
            playEntitlement(req("decorated", {"x": 1}))
        self.assertEqual("9.9.9.9", guard.address_of(req("a").raw_request), "a caller can only add entries in front")

    def test_app_check_is_off_until_the_switch(self):
        self.assertFalse(guard.APP_CHECK)
        self.assertEqual({"region": "r", "max_instances": 2, "enforce_app_check": False}, guard.options("deleteAccount", "r"))


if __name__ == "__main__":
    unittest.main()
