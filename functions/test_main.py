"""The callables through the real Functions library, and what they do to Firestore on the emulator.
Skipped without the packages of requirements.txt; the Firestore part also needs FIRESTORE_EMULATOR_HOST (tools/rules-test)."""
import datetime
import json
import os
import types
import unittest
from contextlib import redirect_stdout
from io import StringIO
from unittest import mock

os.environ.setdefault("GCLOUD_PROJECT", "demo-dnd")
try:
    from flask import Flask
    import main
except ImportError:
    main = None
EMULATOR = os.environ.get("FIRESTORE_EMULATOR_HOST")


@unittest.skipUnless(main, "firebase-functions is not installed")
class CallTest(unittest.TestCase):
    def call(self, function, data, uid=None, app=None):
        from firebase_functions.private import util
        state = util.OnCallTokenState
        tokens = types.SimpleNamespace(auth=state.VALID if uid else state.MISSING, auth_token={"uid": uid} if uid else None,
                                       app=state.VALID if app else state.MISSING, app_token={"sub": app} if app else None)
        with mock.patch.object(util, "on_call_check_tokens", return_value=tokens), redirect_stdout(StringIO()), \
                Flask("t").test_request_context(method="POST", json={"data": data}, headers={"X-Forwarded-For": "1.1.1.1"}) as ctx:
            answer = function(ctx.request)
        return answer.status_code, json.loads(answer.get_data())

    def test_login_is_closed_without_our_kakao_app(self):
        with mock.patch.object(main, "KAKAO_APP_ID", ""), mock.patch.object(main, "_get", side_effect=AssertionError("asked Kakao")):
            self.assertEqual(401, self.call(main.login, {"provider": "kakao", "token": "someone's"})[0])

    def test_login_takes_only_tokens_of_our_kakao_app(self):
        made_for = {"app_id": 7}
        with mock.patch.object(main, "KAKAO_APP_ID", "7"), mock.patch.object(main, "auth") as auth, \
                mock.patch.object(main, "_get", side_effect=lambda url, _: made_for if "token_info" in url else {
                    "id": 12, "kakao_account": {"profile": {"nickname": "n", "profile_image_url": "http://x/y.png"}}}):
            auth.create_custom_token.return_value = b"custom"
            self.assertEqual((200, {"result": {"token": "custom"}}), self.call(main.login, {"provider": "kakao", "token": "ours"}))
            auth.update_user.assert_called_once_with("kakao:12", display_name="n")   # and no picture: nothing shows it
            made_for["app_id"] = 8
            self.assertEqual(401, self.call(main.login, {"provider": "kakao", "token": "theirs"})[0])

    def test_login_refuses_what_it_does_not_know(self):
        for data in ({"provider": "kakao", "token": "x" * 5_000}, {"provider": "warm", "more": 1}, {"provider": 3}, "x"):
            self.assertEqual(400, self.call(main.login, data)[0], str(data)[:40])
        self.assertEqual(200, self.call(main.login, {"provider": "warm"})[0])

    def test_every_call_has_its_door(self):
        if not hasattr(main, "growth_guard"):
            self.skipTest("the doors are connected after the merge")
        for name in main.guard.DOORS:
            code = self.call(getattr(main, name), {"unknown": 1}, uid="shape-" + name)[0]
            self.assertEqual(400, code, name)
            if name != "login":
                self.assertEqual(401, self.call(getattr(main, name), {})[0], name)


@unittest.skipUnless(main and EMULATOR, "needs the Firestore emulator")
class FirestoreTest(CallTest):
    def setUp(self):
        from google.auth.credentials import AnonymousCredentials
        from google.cloud import firestore
        self.db = firestore.Client(project="demo-dnd", credentials=AnonymousCredentials())
        for name in ("weekly", "weeklyRankOwners", "playReceipts", "playHeirs", "growthLog", "growthReview", "users", "social", "friendCodes", "feedback", "ops"):
            for doc in self.db.collection(name).list_documents():
                self.db.recursive_delete(doc)
        patch = mock.patch.object(main.firestore, "client", return_value=self.db)
        patch.start()
        self.addCleanup(patch.stop)

    def ask(self, uid, do, **more):
        return self.call(main.social, {"do": do, **more}, uid)[1]["result"]

    def test_friends_from_the_first_code_to_deletion(self):
        main._stops.update(until=0.0)
        a, b = self.ask("ua", "home"), self.ask("ub", "home")
        self.assertEqual(a["code"], self.ask("ua", "home")["code"])
        self.assertEqual("code", self.ask("ua", "ask", code="22222222")["reason"])
        self.assertTrue(self.ask("ua", "profile", name="민트", picture="app:tube")["ok"])
        self.assertTrue(self.ask("ua", "ask", code=b["code"])["ok"])
        self.assertEqual([("민트", "app:tube")], [(r["name"], r["picture"]) for r in self.ask("ub", "home")["requests"]])
        self.assertEqual([a["code"]], [r["code"] for r in self.ask("ub", "accept", code=a["code"])["friends"]])
        self.assertTrue(self.ask("ua", "send")["friends"][0]["sent"])
        self.assertEqual(1, self.ask("ub", "take")["taken"]["n"])
        self.assertEqual(1, self.ask("ub", "take")["taken"]["n"])
        c = self.ask("uc", "invite", code=a["code"])
        self.assertTrue(c["inviter"])
        self.assertFalse(self.ask("uc", "joined")["counted"])
        self.db.collection("users").document("uc").set({"level": 12})
        self.assertTrue(self.ask("uc", "joined")["counted"])
        self.assertEqual((1, 11), tuple(self.ask("ua", "home")[k] for k in ("invited", "slots")))
        with mock.patch.object(main, "auth"):
            self.call(main.deleteAccount, None, "ua")
        self.assertEqual([], self.ask("ub", "home")["friends"])
        self.assertEqual("code", self.ask("ub", "ask", code=a["code"])["reason"])
        self.assertEqual({"ub", "uc"}, {d.id for d in self.db.collection("social").stream()})
        self.assertEqual(2, len(list(self.db.collection("friendCodes").stream())))

    def test_a_day_of_changes_ends_and_the_switch_closes(self):
        main._stops.update(until=0.0)
        self.ask("ua", "home")
        ref = self.db.collection("social").document("ua")
        me = ref.get().to_dict()
        ref.set({**me, "changes": {"day": main.time.time_ns() // 86_400_000_000_000, "n": main.friends.DAILY_CHANGES}})
        before = ref.get().update_time
        self.assertEqual("tomorrow", self.ask("ua", "take")["reason"])
        self.assertEqual(before, ref.get().update_time, "a refusal writes nothing")
        self.db.collection("ops").document("stops").set({"social": True})
        main._stops.update(until=0.0)
        self.assertEqual("closed", self.ask("ua", "home")["reason"])
        main._stops.update(until=0.0, held={})

    def test_a_reported_name_leaves_the_board(self):
        main._stops.update(until=0.0)
        self.ask("ua", "profile", name="이상한이름")
        board, pid = "2026-W52-C1", main.rank_id("2026-W52-C1", "ua")
        week = self.db.collection("weekly").document(board)
        week.collection("daily").document(pid).set({"owner": "ua"})
        week.collection("scores").document(pid).set({"nick": "이상한이름", "points": 1})
        week.collection("tops").document("000").set({"rows": {pid: {"nick": "이상한이름", "points": 1, "key": "1"}}, "of": 1})
        week.collection("results").document("ua").set({"tier": "top10"})
        for who in ("u1", "u2", "u3"):
            self.assertTrue(self.ask(who, "report", board=board, id=pid)["ok"])
        self.assertEqual("", week.collection("scores").document(pid).get().get("nick"))
        self.assertEqual("", week.collection("tops").document("000").get().to_dict()["rows"][pid]["nick"])
        self.assertTrue(self.ask("ua", "home")["hidden"])
        self.assertEqual("frame", self.ask("ua", "profile", frame="rank_first")["reason"])
        self.assertEqual(["rank_top10"], self.ask("ua", "frames", board=board)["frames"])
        self.assertTrue(self.ask("ua", "profile", frame="rank_top10")["ok"])

    def test_three_notes_a_day(self):
        main._stops.update(until=0.0)
        note = {"kind": "idea", "text": "더 크게 해주세요\x00", "level": 3, "version": "1"}
        got = [self.call(main.sendFeedback, note, "uf")[1]["result"]["ok"] for _ in range(2)]
        main.guard.LIMITER.seen.clear()
        got += [self.call(main.sendFeedback, note, "uf")[1]["result"]["ok"] for _ in range(2)]
        self.assertEqual([True, True, True, False], got)
        kept = [d.to_dict() for d in self.db.collection("feedback").stream()]
        self.assertEqual({"더 크게 해주세요"}, {d["text"] for d in kept})
        self.assertNotIn("uf", str([{k: v for k, v in d.items() if k != "at"} for d in kept]).replace("uffix", ""))
        import retention
        retention.sweep_feedback(self.db, datetime.datetime.now(datetime.timezone.utc) + datetime.timedelta(days=181))
        self.assertEqual([], list(self.db.collection("feedback").stream()))

    def left(self):
        return sorted(doc.reference.path for name in ("scores", "tops", "daily", "results", "champions", "runs", "weeks", "growthLog", "growthReview", "users")
                      for doc in self.db.collection_group(name).stream())

    def test_a_board_is_swept_with_its_notes(self):
        import retention
        for board in ("2027-W01-C1", "2027-W02-C1"):
            ref = self.db.collection("weekly").document(board)
            ref.set({"settled": True})
            for n in range(3):
                ref.collection("daily").document(f"p{n}").set({"owner": f"u{n}"})
                ref.collection("scores").document(f"p{n}").set({"points": n})
                ref.collection("results").document(f"u{n}").set({"rank": n})
                ref.collection("rejected").document(f"p{n}").collection("runs").document("r").set({"reason": "x"})
                self.db.collection("weeklyRankOwners").document(f"u{n}").collection("weeks").document(board).set({"at": 1})
        kept = [path for path in self.left() if "W02" in path]
        self.assertEqual(3, retention.sweep(self.db, "2027-W01-C1"))
        self.assertEqual(0, retention.sweep(self.db, "2027-W01-C1"), "a second time changes nothing")
        self.assertEqual(kept, self.left())
        self.assertFalse(self.db.collection("weekly").document("2027-W01-C1").get().exists)

    def test_the_week_that_is_swept_is_long_over(self):
        import retention
        today = datetime.date(2027, 3, 8)
        self.assertEqual(9, (today - retention.old_day(today)).days // 7)

    def run_of(self, uid, points, power, gained=5):
        """One contest run: opened, played for a minute, sent."""
        run = self.call(main.beginContest, {}, uid)[1]["result"]
        day = main.time.time_ns() // 86_400_000_000_000
        for doc in self.db.collection("weekly").document(main.contest_board(datetime.date(1970, 1, 1) + datetime.timedelta(days=day))).collection("daily").stream():
            runs = doc.to_dict()["runs"]
            if run["runId"] in runs:
                runs[run["runId"]]["startedAtMs"] -= 60_000
                doc.reference.set({"runs": runs}, merge=True)
        payload = {"runId": run["runId"], "points": points, "titleId": "", "moves": [{"rowId": 1, "atMs": 900}], "build": "{}"}
        result = {"points": points, "swipeLimit": main.weekly_rank_swipes, "league": 0, "face": "", "gained": gained, "power": power}
        with mock.patch.object(main, "replay_contest", return_value=result):
            return self.call(main.submitContest, payload, uid)[1]["result"]

    def test_impossible_growth_stays_off_the_board_and_deletion_takes_everything(self):
        if not hasattr(main, "growth_guard"):
            self.skipTest("growth_guard is connected after the merge")
        import weekly_rank
        main.weekly_rank_swipes = weekly_rank.CONTEST_SWIPES
        if main.rank_closed(main.time.time_ns() // 1_000_000):
            self.skipTest("the week is closing")
        with mock.patch.dict(os.environ, GROWTH_GUARD="hold"), mock.patch.object(main.growth_guard, "LIMITS", [[0, 2_000, 4_000, 6_000]]), \
                mock.patch.object(main.growth_guard, "OPENED", main.time.time_ns() // 86_400_000_000_000 - 1):
            honest, forged = self.run_of("honest", 3_200, 3_000), self.run_of("forged", 90_000, 89_000)
            self.assertEqual((True, None), (honest["accepted"], honest.get("held")))
            self.assertEqual((True, True), (forged["accepted"], forged.get("held")))
            self.assertEqual([3_200], [doc.get("points") for doc in self.db.collection_group("scores").stream()])
            pages = {doc.id: doc.to_dict() for doc in self.db.collection_group("tops").stream()}
            self.assertEqual({"000": [3_200], "all": [5]}, {name: [r["points"] for r in p["rows"].values()] for name, p in pages.items()})
            self.assertEqual((True, 1), (self.run_of("honest", 3_500, 3_000, gained=9)["accepted"], pages["000"]["of"]))
            pages = {doc.id: doc.to_dict() for doc in self.db.collection_group("tops").stream()}
            self.assertEqual({"000": ({"3500": 1}, 1), "all": ({"9": 1}, 1)}, {name: (p["steps"], p["of"]) for name, p in pages.items()})
            self.assertEqual(["forged"], [doc.id for doc in self.db.collection("growthReview").stream()])
            self.db.collection("growthLog").document("forged").set({"cleared": True})
            self.assertIsNone(self.run_of("forged", 90_100, 89_000).get("held"), "the owner let this player through")
            self.assertEqual(2, self.db.collection_group("tops").get()[0].get("of"))
            with mock.patch.object(main, "auth") as auth:
                for uid in ("honest", "forged"):
                    self.assertEqual(200, self.call(main.deleteAccount, None, uid)[0])
                self.assertEqual(2, auth.delete_user.call_count)
            self.assertEqual([], [path for path in self.left() if "/tops/" not in path])
            self.assertEqual([({}, {}, 0)] * 2, [(p["rows"], p["steps"], p["of"]) for p in (d.to_dict() for d in self.db.collection_group("tops").stream())])

    def test_purchases_move_from_the_guest_and_survive_a_deleted_account(self):
        import play_billing as pb
        raw = {"guest-token": dict(purchaseState=0, orderId="o1", obfuscatedExternalAccountId=pb.account_key("ghost"))}
        play = types.SimpleNamespace(get=lambda sku, token: raw[token])
        verify = lambda uid: self.call(main.verifyPlayPurchase, {"productId": "data_100", "purchaseToken": "guest-token"}, uid)[1]["result"]
        nobody = types.SimpleNamespace(provider_data=[], email=None, phone_number=None)
        with mock.patch.object(main, "_play", return_value=play), mock.patch.object(main, "auth") as auth:
            auth.UserNotFoundError = KeyError
            grant = verify("ghost")["grant"]
            self.assertTrue(grant["claimId"].startswith("play-order:"))
            self.assertEqual("account_mismatch", verify("real")["reason"])
            auth.get_user.return_value = types.SimpleNamespace(provider_data=["google"], email=None, phone_number=None)
            self.assertFalse(self.call(main.adoptGuest, {"guest": "ghost"}, "real")[1]["result"]["ok"])
            auth.get_user.return_value = nobody
            self.assertTrue(self.call(main.adoptGuest, {"guest": "ghost"}, "real")[1]["result"]["ok"])
            auth.delete_user.assert_called_once_with("ghost")
            self.assertEqual(grant, verify("real")["grant"])
            main.PlayStore(self.db).void(pb.digest("guest-token"), pb.digest("o1"), False)
            self.assertEqual([grant["claimId"]], self.call(main.playEntitlement, {}, "real")[1]["result"]["revokedOneTimeClaims"])
            self.call(main.deleteAccount, None, "real")
            self.assertEqual([None], [d.get("owner") for d in self.db.collection("playReceipts").stream()])
            self.assertEqual([], list(self.db.collection("playHeirs").stream()))


if __name__ == "__main__":
    unittest.main()
