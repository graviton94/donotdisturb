"""Do Not Disturb! Cloud Functions (Blaze, Python). Deployed by .github/workflows/functions.yml.
Same login pattern as the sister app mint-and-friends.

- login(provider, token): checks a Kakao access token with Kakao and returns a Firebase custom token.
    uid = "kakao:<Kakao user id>". Only tokens issued to our Kakao app (KAKAO_APP_ID) pass; without that id nobody does.
- deleteAccount(): deletes the signed-in user's cloud save (users/{uid}) and the Firebase user (Play policy: in-app deletion).
"""
import datetime
import functools
import hashlib
import json
import os
import re
import secrets
import time
import urllib.error
import urllib.request

import google.auth
from google.api_core.exceptions import AlreadyExists
from google.cloud.firestore_v1.base_query import FieldFilter
from google.auth import exceptions as auth_errors, impersonated_credentials
from google.auth.transport.requests import AuthorizedSession

from firebase_admin import auth, firestore, initialize_app
from firebase_functions import https_fn, pubsub_fn, scheduler_fn
from play_billing import Billing, DAY_MS, Publisher, PublisherError, ReceiptError, SCOPE, account_key
from play_store import PlayStore
import growth_guard
import guard
import retention
import social as friends
from rank_replay import replay, replay_contest
from weekly_rank import (CHALLENGE_MS, board_for, rank_id, accept_attempt,
                         attempt_shape, checking, issue_run, open_run, reject_run, replay_reason, run_id_ok, season_score,
                         CONTEST_ATTEMPTS, CONTEST_MS, contest_board, contest_entry, contest_reason, contest_shape,
                         contest_week, rank_closed, reject_contest, turn_page, by_league, face, league_key, tier, week_league, next_board, crowns, champion)

initialize_app()

# Next to that project's Firestore. The deploy reads it too, so the workflow sets it for the deploy step as well as in .env.
REGION = os.environ.get('DND_REGION') or 'us-central1'

# Our Kakao app's numeric id (Kakao Developers → app → App ID), from functions/.env written by the workflow.
KAKAO_APP_ID = (os.environ.get('KAKAO_APP_ID') or '').strip()
if KAKAO_APP_ID and not KAKAO_APP_ID.isdigit():
    print('KAKAO_APP_ID is not numeric: kakao sign-in stays closed')
    KAKAO_APP_ID = ''

_PROFILE_URLS = {'kakao': 'https://kapi.kakao.com/v2/user/me'}


class _NotOurToken(Exception):
    pass


def _get(url: str, token: str) -> dict:
    req = urllib.request.Request(url, headers={'Authorization': f'Bearer {token}'})
    with urllib.request.urlopen(req, timeout=8) as r:
        return json.load(r)


def _kakao_is_ours(token: str) -> None:
    if not KAKAO_APP_ID:   # any app's token would pass for the person who gave it to that app
        raise _NotOurToken()
    info = _get('https://kapi.kakao.com/v1/user/access_token_info', token)
    if str(info.get('app_id')) != KAKAO_APP_ID:
        raise _NotOurToken()


def _profile(provider: str, token: str) -> tuple[str, str | None]:
    """(provider user id, nickname). Raises on a bad token."""
    if provider == 'kakao':
        _kakao_is_ours(token)
    body = _get(_PROFILE_URLS[provider], token)
    profile = (body.get('kakao_account') or {}).get('profile') or {}
    props = body.get('properties') or {}
    return str(body['id']), profile.get('nickname') or props.get('nickname')


@https_fn.on_call(**guard.options('login', REGION))
@guard.guarded(https_fn, 'login')
def login(req: https_fn.CallableRequest) -> dict:
    data = req.data if isinstance(req.data, dict) else {}
    provider, token = data.get('provider'), data.get('token')
    if provider == 'warm':  # the app wakes this instance while the title screen is up (cold start ~ several s)
        return {}
    if provider not in _PROFILE_URLS or not isinstance(token, str) or not token or len(token) > 4096:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.INVALID_ARGUMENT, 'provider and token required')
    try:
        pid, name = _profile(provider, token)
    except _NotOurToken as e:
        print('login: a kakao token made for another app' if KAKAO_APP_ID else 'login: KAKAO_APP_ID is not set')
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAUTHENTICATED, 'token not accepted') from e
    except urllib.error.HTTPError as e:
        print(f'login: {provider} refused the token ({e.code})')
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAUTHENTICATED, 'token not accepted') from e
    except Exception as e:
        print(f'login: {provider} check failed: {type(e).__name__}')
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAVAILABLE, 'could not check the token') from e

    uid = f'{provider}:{pid}'[:128]
    fields = {'display_name': (name or '')[:100] or None}
    try:
        auth.update_user(uid, **fields)
    except auth.UserNotFoundError:
        auth.create_user(uid=uid, **fields)
    return {'token': auth.create_custom_token(uid, {'provider': provider}).decode()}


@https_fn.on_call(**guard.options('deleteAccount', REGION))
@guard.guarded(https_fn, 'deleteAccount')
def deleteAccount(req: https_fn.CallableRequest) -> dict:  # noqa: N802 (the name the app calls)
    if req.auth is None:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAUTHENTICATED, 'login required')
    uid = req.auth.uid
    db = firestore.client()
    db.collection('users').document(uid).delete()
    PlayStore(db).release(account_key(uid))
    growth_guard.forget(db, uid)
    _forget_social(db, uid)
    owned_weeks = db.collection('weeklyRankOwners').document(uid).collection('weeks')
    for record in owned_weeks.stream():
        league_ref = db.collection('weekly').document(record.id)
        public_id = rank_id(record.id, uid)
        _leave_tops(db, league_ref, public_id)
        league_ref.collection('scores').document(public_id).delete()
        league_ref.collection('daily').document(public_id).delete()
        result = league_ref.collection('results').document(uid)
        settled = result.get().to_dict() or {}
        if settled.get('rank') == 1:   # last week's crown shown on the following board
            following = next_board(record.id)
            crown = db.collection('weekly').document(following).collection('champions').document(f"{settled.get('league', 0):03d}")
            if (crown.get().to_dict() or {}).get('id') == rank_id(following, uid):
                crown.delete()
        result.delete()
        rejected = league_ref.collection('rejected').document(public_id).collection('runs')
        for attempt in rejected.stream():
            attempt.reference.delete()
        record.reference.delete()
    auth.delete_user(uid)
    return {'ok': True}


def _leave_tops(db, week, public_id: str) -> None:
    """Off the pages the phones read."""
    @firestore.transactional
    def leave(tx):
        entry = week.collection("daily").document(public_id).get(transaction=tx).to_dict() or {}
        shown = entry.get("shown", {})
        pages = {name: (week.collection("tops").document(name).get(transaction=tx).to_dict(), shown[kind])
                 for name, kind in ((f"{entry.get('league') or 0:03d}", "points"), ("all", "gained")) if kind in shown}
        for name, (page, before) in pages.items():
            tx.set(week.collection("tops").document(name), turn_page(page, public_id, before, None))

    leave(db.transaction())


@functools.cache
def _play():
    """Play Console trusts one service account (PLAY_SERVICE_ACCOUNT, functions/.env): borrow it for this one scope."""
    robot = os.environ.get("PLAY_SERVICE_ACCOUNT")
    credentials, _ = google.auth.default(scopes=["https://www.googleapis.com/auth/cloud-platform"] if robot else [SCOPE])
    if robot:
        credentials = impersonated_credentials.Credentials(credentials, robot, [SCOPE], lifetime=3600)
    return Publisher(AuthorizedSession(credentials))


def _billing():
    return Billing(_play(), PlayStore(firestore.client()),
                   allow_test=os.environ.get("PLAY_ALLOW_TEST_PURCHASES") == "true")


def _billing_call(req, operation):
    if req.auth is None:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAUTHENTICATED, "login required")
    data = req.data if isinstance(req.data, dict) else {}
    billing = _billing()
    try:
        return operation(billing, req.auth.uid, data)
    except ReceiptError as error:
        return {"ok": False, "reason": str(error)}
    except (PublisherError, OSError, auth_errors.GoogleAuthError) as error:
        print(f"play: cannot check ({getattr(error, 'status', type(error).__name__)})")
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAVAILABLE, "Play verification unavailable") from None


@https_fn.on_call(**guard.options('verifyPlayPurchase', REGION))
@guard.guarded(https_fn, 'verifyPlayPurchase')
def verifyPlayPurchase(req: https_fn.CallableRequest) -> dict:
    return _billing_call(req, lambda service, uid, data: service.sync(
        data.get("productId"), data.get("purchaseToken"), uid))


@https_fn.on_call(**guard.options('adoptGuest', REGION))
@guard.guarded(https_fn, 'adoptGuest')
def adoptGuest(req: https_fn.CallableRequest) -> dict:
    """Bought without signing in, signed in later: the hidden account's purchases move over and that account goes away.
    Only the phone that made it knows its id, and only an account without any sign-in method can be taken."""
    guest = req.data["guest"]
    if _guest(req) or ":" in guest or guest == req.auth.uid:
        return {"ok": False, "reason": "guest"}
    try:
        hidden = auth.get_user(guest)
    except (auth.UserNotFoundError, ValueError):
        return {"ok": True}
    if hidden.provider_data or hidden.email or hidden.phone_number:
        return {"ok": False, "reason": "guest"}
    PlayStore(firestore.client()).move(account_key(guest), account_key(req.auth.uid))
    auth.delete_user(guest)
    return {"ok": True}


@https_fn.on_call(**guard.options('playEntitlement', REGION))
@guard.guarded(https_fn, 'playEntitlement')
def playEntitlement(req: https_fn.CallableRequest) -> dict:
    return _billing_call(req, lambda service, uid, _: {**service.status(uid), "billingAccountKey": account_key(uid)})


@pubsub_fn.on_message_published(topic="play-billing-rtdn", region=REGION, retry=True)
def receivePlayPurchase(event: pubsub_fn.CloudEvent[pubsub_fn.MessagePublishedData]) -> None:
    try:
        payload = event.data.message.json
        _billing().notification(payload)
    except (ValueError, KeyError, ReceiptError):
        # Invalid messages never reach the ledger. Transient Publisher failures retry.
        return
    except PublisherError:
        raise RuntimeError("Play verification unavailable") from None


@scheduler_fn.on_schedule(schedule="17 * * * *", timezone=scheduler_fn.Timezone("UTC"), region=REGION)
def reconcileVoidedPlayPurchases(event: scheduler_fn.ScheduledEvent) -> None:
    service = _billing()
    end = service.clock()
    try:
        # Overlap and replay protect against late records and a missed schedule.
        for record in service.play.voided(end - 29 * DAY_MS, end):
            order = record.get("orderId")
            service.void(record["purchaseToken"], order)
    except PublisherError:
        raise RuntimeError("Play refund reconciliation unavailable") from None


_stops = {"until": 0.0, "held": {}}


def _stopped(db, what):
    """ops/stops {social: true, feedback: true}, written by hand in the console: closes a feature within five minutes, no deploy."""
    if time.monotonic() >= _stops["until"]:
        _stops.update(until=time.monotonic() + 300, held=db.collection("ops").document("stops").get().to_dict() or {})
    return bool(_stops["held"].get(what))


def _guest(req):
    """An account made only to keep a purchase has no person to be friends with, and anyone can make thousands."""
    return ((req.auth.token or {}).get("firebase") or {}).get("sign_in_provider") == "anonymous"


@https_fn.on_call(**guard.options('social', REGION))
@guard.guarded(https_fn, 'social')
def social(req: https_fn.CallableRequest) -> dict:
    """Everything about profiles and friends. One transaction reads and writes this player's document and at most the other
    players' the request names; the answer is always this player's whole view, so the phone never asks twice."""
    data, uid, db = req.data, req.auth.uid, firestore.client()
    if _guest(req):
        return {"ok": False, "reason": "guest"}
    if _stopped(db, "social"):
        return {"ok": False, "reason": "closed"}
    do, code = data["do"], data.get("code")
    day = time.time_ns() // 1_000_000 // DAY_MS
    players, codes = db.collection("social"), db.collection("friendCodes")
    if do in ("ask", "accept", "drop", "block", "invite") and not (code and friends.CODE.fullmatch(code)):
        return {"ok": False, "reason": "code"}

    def named(tx):
        """The uid a report from the ranking is about."""
        board, public_id = data.get("board") or "", data.get("id") or ""
        if not re.fullmatch(r"\d{4}-W\d{2}-[CL]1", board) or not re.fullmatch(r"[0-9a-f]{64}", public_id):
            return None
        return (db.collection("weekly").document(board).collection("daily").document(public_id).get(transaction=tx).to_dict() or {}).get("owner")

    @firestore.transactional
    def work(tx):
        read = lambda who: players.document(who).get(transaction=tx).to_dict() if who else None
        me = read(uid)
        fresh = me is None
        if fresh:
            me = friends.new_player(friends.new_code(), day)
        if do == "home" and not fresh:
            return friends.view(me, day)
        friends.tidy(me, day)
        if not friends.spend(me, day):
            return {**friends.view(me, day), "ok": False, "reason": "tomorrow"}   # nothing is written any more today
        reason, others, hidden, pages = None, {}, None, {}   # others: uid -> the document to write back
        if do == "profile":
            reason = friends.set_profile(me, data, day)
        elif do in ("ask", "invite"):
            tried = friends.today(me, "codes", day)
            tried["n"] = tried.get("n", 0) + 1
            if tried["n"] > friends.DAILY_CODES:
                reason = "tomorrow"
            else:
                them = (codes.document(code).get(transaction=tx).to_dict() or {}).get("uid")
                other = me if them == uid else read(them)
                if not other:
                    reason = "code"
                else:
                    reason = (friends.ask if do == "ask" else friends.accept_invite)(uid, me, them, other, day)
                    if not reason:
                        others[them] = other
        elif do == "accept":
            them = me["requests"].get(code, {}).get("uid")
            other = read(them)
            if other:
                reason = friends.join(uid, me, them, other)
                if not reason:
                    others[them] = other
            else:
                me["requests"].pop(code, None)
                reason = "gone"
        elif do in ("drop", "block"):
            held = me["friends"].get(code) or me["requests"].get(code) or me["asked"].get(code)
            if held:
                other = read(held["uid"])
                friends.part(me, code, other, do == "block")
                if other:
                    others[held["uid"]] = other
        elif do == "report":
            told = friends.today(me, "told", day)
            told["n"] = told.get("n", 0) + 1
            held = me["friends"].get(code) or me["requests"].get(code) if code else None
            them = held["uid"] if held else named(tx)
            if told["n"] <= 5 and them and them != uid:
                other = read(them)
                if other and friends.report(other, me["code"]):
                    others[them] = other
                    if other["hidden"] and not held:   # and off the board it was reported on
                        week = db.collection("weekly").document(data["board"])
                        hidden = week.collection("scores").document(data["id"])
                        league = (hidden.get(transaction=tx).to_dict() or {}).get("league") or 0
                        for page in (week.collection("tops").document(name) for name in (f"{league:03d}", "all")):
                            listed = page.get(transaction=tx).to_dict() or {}
                            if data["id"] in listed.get("rows", {}):
                                listed["rows"][data["id"]]["nick"] = ""
                                pages[page] = listed
        elif do == "send":
            given = friends.today(me, "sent", day).get("to", [])
            left = {r["uid"]: c for c, r in me["friends"].items() if c not in given and (not code or c == code)}
            found = {snap.id: snap.to_dict() for snap in db.get_all([players.document(u) for u in left], transaction=tx)} if left else {}
            changed = friends.send(uid, me, {left[u]: doc for u, doc in found.items() if doc}, day)
            others = {u: found[u] for u, c in left.items() if c in changed}
            for u, c in left.items():
                if found.get(u) is None:   # that account was deleted
                    del me["friends"][c]
        elif do == "take":
            friends.take(me, day)
        elif do == "frames":
            board = data.get("board") or ""
            if re.fullmatch(r"\d{4}-W\d{2}-[CL]1", board):
                won = (db.collection("weekly").document(board).collection("results").document(uid).get(transaction=tx).to_dict() or {}).get("tier")
                frame = friends.RANK_FRAMES.get(won)
                if frame and frame not in me["frames"]:
                    me["frames"].append(frame)
        elif do == "joined" and me.get("inviter") and not me.get("counted"):
            level = (db.collection("users").document(uid).get(["level"], transaction=tx).to_dict() or {}).get("level") or 0
            other = read(me["inviter"])
            if friends.count_invite(me, other, level):
                others[me["inviter"]] = other
        if fresh:
            tx.create(codes.document(me["code"]), {"uid": uid})
        tx.set(players.document(uid), me)
        for who, doc in others.items():
            tx.set(players.document(who), doc)
        if hidden:
            tx.set(hidden, {"nick": ""}, merge=True)
        for page, listed in pages.items():
            tx.set(page, listed)
        return {**friends.view(me, day), **({"ok": False, "reason": reason} if reason else {})}

    return work(db.transaction())


def _forget_social(db, uid):
    ref = db.collection("social").document(uid)
    me = ref.get().to_dict()
    for snap in db.collection("feedback").where(filter=FieldFilter("who", "==", _who(uid))).stream():
        snap.reference.delete()
    if not me:
        return
    near = {r["uid"] for box in ("friends", "requests", "asked") for r in me.get(box, {}).values()}

    @firestore.transactional
    def leave(tx, them):
        other = them.get(transaction=tx).to_dict()
        if other:
            friends.part(other, me["code"], None, False)
            tx.set(them, other)

    for them in near:
        leave(db.transaction(), db.collection("social").document(them))
    db.collection("friendCodes").document(me["code"]).delete()
    ref.delete()


def _who(uid):
    return hashlib.sha256(f"feedback:{uid}".encode()).hexdigest()[:24]


FEEDBACK_DAILY = 3


@https_fn.on_call(**guard.options('sendFeedback', REGION))
@guard.guarded(https_fn, 'sendFeedback')
def sendFeedback(req: https_fn.CallableRequest) -> dict:  # noqa: N802
    """At most FEEDBACK_DAILY short notes a day from one player: the document names themselves are the count.
    The note carries no account id, only a hash that deleteAccount can find it by. retention.py removes it later."""
    db, uid = firestore.client(), req.auth.uid
    if _guest(req) or _stopped(db, "feedback"):
        return {"ok": False, "reason": "closed"}
    text = "".join(c for c in req.data["text"] if c == "\n" or c.isprintable()).strip()
    if len(text) < 5:
        return {"ok": False, "reason": "short"}
    day, who = time.time_ns() // 1_000_000 // DAY_MS, _who(uid)
    for n in range(FEEDBACK_DAILY):
        try:
            db.collection("feedback").document(f"{day}-{who}-{n}").create(
                {"who": who, "kind": req.data["kind"], "text": text, "level": req.data["level"], "version": req.data["version"],
                 "at": firestore.SERVER_TIMESTAMP})
            return {"ok": True, "left": FEEDBACK_DAILY - 1 - n}
        except AlreadyExists:
            continue
    return {"ok": False, "reason": "tomorrow"}


def _rank_context(req):
    if req.auth is None:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAUTHENTICATED, "login required")
    now = time.time_ns() // 1_000_000
    utc_day = now // DAY_MS
    date = datetime.date(1970, 1, 1) + datetime.timedelta(days=utc_day)
    board = board_for(date)
    db = firestore.client()
    uid = req.auth.uid
    return now, utc_day, date, board, db, uid, rank_id(board, uid)


@https_fn.on_call(**guard.options('beginWeeklyL1', REGION))
@guard.guarded(https_fn, 'beginWeeklyL1')
def beginWeeklyL1(req: https_fn.CallableRequest) -> dict:
    now, day, _, board, db, uid, public_id = _rank_context(req)
    if rank_closed(now):
        return {"ok": False, "reason": "week_closed"}
    if (now + CHALLENGE_MS) // DAY_MS != day:
        return {"ok": False, "reason": "day_ending"}
    ref = db.collection("weekly").document(board)
    private = ref.collection("daily").document(public_id)
    owner = db.collection("weeklyRankOwners").document(uid).collection("weeks").document(board)
    run_id = secrets.token_hex(16)

    @firestore.transactional
    def issue(tx):
        header = ref.get(transaction=tx).to_dict() or {}
        old = private.get(transaction=tx).to_dict() or {}
        runs = issue_run(old.get("runs", {}), run_id, day, now)
        if header.get("settled") or runs is None:
            return {"ok": False, "reason": "attempt_limit"}
        tx.set(private, {"owner": uid, "runs": runs}, merge=True)
        tx.set(owner, {"at": firestore.SERVER_TIMESTAMP})
        return {"ok": True, "runId": run_id, "utcDay": day, "durationMs": CHALLENGE_MS}

    return issue(db.transaction())


@https_fn.on_call(**guard.options('submitWeeklyL1', REGION))
@guard.guarded(https_fn, 'submitWeeklyL1')
def submitWeeklyL1(req: https_fn.CallableRequest) -> dict:
    now, day, date, board, db, uid, public_id = _rank_context(req)
    payload = req.data
    if not isinstance(payload, dict) or not run_id_ok(payload.get("runId")):
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.INVALID_ARGUMENT, "invalid attempt")
    ref = db.collection("weekly").document(board)
    private = ref.collection("daily").document(public_id)
    public = ref.collection("scores").document(public_id)
    run_id = payload["runId"]
    check_id = secrets.token_hex(16)

    @firestore.transactional
    def reserve(tx):
        old = private.get(transaction=tx).to_dict() or {}
        runs = old.get("runs", {})
        run = open_run(runs, run_id, day)
        if not run:
            return None, "invalid_or_used_run"
        if checking(run, now):
            return None, "processing"
        runs[run_id] = {**run, "checkId": check_id, "checkingUntil": now + 15_000}
        tx.set(private, {"runs": runs}, merge=True)
        return run, None

    run, rejected = reserve(db.transaction())
    if rejected:
        return {"accepted": False, "reason": rejected}
    reason = reject_run(payload, day, now - run["startedAtMs"]) if attempt_shape(payload) else "invalid_payload"
    if not reason:
        try:
            result = replay(day, payload)
            reason = replay_reason(payload, result, day)
            league = None if reason else week_league(None, result["league"])
            aside = not reason and growth_guard.held(db, uid, board, result.get("power"), now)
        except (KeyError, ValueError, OSError):
            # The lease expires shortly and the host may retry the same run.
            raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAVAILABLE, "rank verification unavailable") from None

    @firestore.transactional
    def update(tx):
        header = ref.get(transaction=tx).to_dict() or {}
        old = private.get(transaction=tx).to_dict() or {}
        runs = old.get("runs", {})
        current = open_run(runs, run_id, day)
        if header.get("settled") or not current or current.get("checkId") != check_id:
            return {"accepted": False, "reason": "invalid_or_used_run"}
        runs[run_id] = {**current, "used": True}
        if reason:
            quarantine = ref.collection("rejected").document(public_id).collection("runs").document(run_id)
            tx.set(quarantine, {"reason": reason, "at": firestore.SERVER_TIMESTAMP})
            tx.set(private, {"runs": runs}, merge=True)
            return {"accepted": False, "reason": reason}
        daily = accept_attempt(old.get("days", {}), date.toordinal(), run["attempt"], payload["points"])
        total, days, key = season_score(daily, date, public_id)
        shown = friends.badge(db.collection("social").document(uid).get(transaction=tx).to_dict())
        held = week_league(old.get("league"), league)
        listed = old.get("shown", {})
        entry = {"days": daily, "owner": uid, "runs": runs, "league": held, "shown": listed}
        if aside:
            tx.set(private, entry)
            return {"accepted": True, "points": payload["points"], "league": held, "held": True}
        page = ref.collection("tops").document(f"{held:03d}")
        row = {"name": "#" + public_id[:6], "titleId": payload["titleId"], "face": face(result), **shown}
        turned = turn_page(page.get(transaction=tx).to_dict(), public_id, listed.get("points"), {**row, "points": total, "key": key})
        tx.set(private, {**entry, "shown": {"points": total}})
        tx.set(page, turned)
        tx.set(public, {**row, "points": total, "days": days, "league": held, "rankKey": league_key(held, key), "at": firestore.SERVER_TIMESTAMP})
        return {"accepted": True, "points": payload["points"], "league": held}

    return update(db.transaction())


@https_fn.on_call(**guard.options('beginContest', REGION))
@guard.guarded(https_fn, 'beginContest')
def beginContest(req: https_fn.CallableRequest) -> dict:  # noqa: N802
    """Weekly contest: hand out one of today's runs. Everyone plays their own deck."""
    now, day, date, _, db, uid, _ = _rank_context(req)
    if rank_closed(now):
        return {"ok": False, "reason": "week_closed"}
    board = contest_board(date)
    public_id = rank_id(board, uid)
    ref = db.collection("weekly").document(board)
    private = ref.collection("daily").document(public_id)
    owner = db.collection("weeklyRankOwners").document(uid).collection("weeks").document(board)
    run_id = secrets.token_hex(16)

    @firestore.transactional
    def issue(tx):
        header = ref.get(transaction=tx).to_dict() or {}
        old = private.get(transaction=tx).to_dict() or {}
        runs = issue_run(old.get("runs", {}), run_id, day, now, CONTEST_ATTEMPTS)
        if header.get("settled") or runs is None:
            return {"ok": False, "reason": "attempt_limit"}
        tx.set(private, {"owner": uid, "runs": runs}, merge=True)
        tx.set(owner, {"at": firestore.SERVER_TIMESTAMP})
        return {"ok": True, "runId": run_id, "week": contest_week(day), "durationMs": CONTEST_MS,
                "left": CONTEST_ATTEMPTS - runs[run_id]["attempt"]}

    return issue(db.transaction())


@https_fn.on_call(**guard.options('submitContest', REGION))
@guard.guarded(https_fn, 'submitContest')
def submitContest(req: https_fn.CallableRequest) -> dict:  # noqa: N802
    """Replay the run in the Kotlin core and keep the player's best score of the week, and beside it the most points
    won by swiping in one run. That number only ever comes from the replay; the phone does not send it."""
    now, today, _, _, db, uid, _ = _rank_context(req)
    payload = req.data
    if not isinstance(payload, dict) or not run_id_ok(payload.get("runId")):
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.INVALID_ARGUMENT, "invalid run")
    run_id = payload["runId"]
    check_id = secrets.token_hex(16)
    # a run opened just before midnight still belongs to the day (and week) it was opened on
    for day in (today, today - 1):
        board = contest_board(datetime.date(1970, 1, 1) + datetime.timedelta(days=day))
        public_id = rank_id(board, uid)
        ref = db.collection("weekly").document(board)
        private = ref.collection("daily").document(public_id)
        if open_run((private.get().to_dict() or {}).get("runs", {}), run_id, day):
            break
    else:
        return {"accepted": False, "reason": "invalid_or_used_run"}
    public = ref.collection("scores").document(public_id)

    @firestore.transactional
    def reserve(tx):
        runs = (private.get(transaction=tx).to_dict() or {}).get("runs", {})
        run = open_run(runs, run_id, day)
        if not run:
            return None, "invalid_or_used_run"
        if checking(run, now):
            return None, "processing"
        runs[run_id] = {**run, "checkId": check_id, "checkingUntil": now + 15_000}
        tx.set(private, {"runs": runs}, merge=True)
        return run, None

    run, rejected = reserve(db.transaction())
    if rejected:
        return {"accepted": False, "reason": rejected}
    reason = reject_contest(payload, now - run["startedAtMs"]) if contest_shape(payload) else "invalid_payload"
    if not reason:
        try:
            result = replay_contest(contest_week(day), payload)
            reason = contest_reason(payload, result)
            if not reason:
                week_league(None, result["league"])
            aside = not reason and growth_guard.held(db, uid, board, result.get("power"), now)
        except (KeyError, ValueError, OSError):
            raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAVAILABLE, "rank verification unavailable") from None

    @firestore.transactional
    def update(tx):
        header = ref.get(transaction=tx).to_dict() or {}
        old = private.get(transaction=tx).to_dict() or {}
        runs = old.get("runs", {})
        current = open_run(runs, run_id, day)
        if header.get("settled") or not current or current.get("checkId") != check_id:
            return {"accepted": False, "reason": "invalid_or_used_run"}
        runs[run_id] = {**current, "used": True}
        if reason:
            tx.set(ref.collection("rejected").document(public_id).collection("runs").document(run_id),
                   {"reason": reason, "at": firestore.SERVER_TIMESTAMP})
            tx.set(private, {"runs": runs}, merge=True)
            return {"accepted": False, "reason": reason}
        kept, entry = contest_entry(old, result, now, public_id)
        shown = {"nick": "", "picture": "", "frame": "", **friends.badge(db.collection("social").document(uid).get(transaction=tx).to_dict())} if entry else {}
        if not entry or aside:
            tx.set(private, {"runs": runs, **kept}, merge=True)
        else:
            row, listed = {"name": "#" + public_id[:6], "titleId": payload["titleId"], **shown}, dict(old.get("shown", {}))
            pages = []
            for name, kind, key, look in ((f"{kept['league']:03d}", "points", "rankKey", "face"), ("all", "gained", "gainedKey", "gainedFace")):
                if kind in entry:
                    page = ref.collection("tops").document(name)
                    pages.append((page, turn_page(page.get(transaction=tx).to_dict(), public_id, listed.get(kind),
                                                  {**row, "face": entry[look], "points": entry[kind], "key": entry[key].split(":")[-1]})))
                    listed[kind] = entry[kind]
            tx.set(private, {"runs": runs, **kept, "shown": listed}, merge=True)
            for page, turned in pages:
                tx.set(page, turned)
            tx.set(public, {**entry, **row, "at": firestore.SERVER_TIMESTAMP}, merge=True)
        return {"accepted": True, "points": result["points"], "best": kept["best"], "league": kept["league"],
                "gained": result["gained"], "gainedBest": kept["gained"], **({"held": True} if aside else {})}

    return update(db.transaction())


@scheduler_fn.on_schedule(schedule='10 0 * * 1', timezone=scheduler_fn.Timezone('UTC'), region=REGION)
def settleWeekly(event: scheduler_fn.ScheduledEvent) -> None:  # noqa: N802
    """Monday 00:10 UTC (09:10 KST): rank the UTC ISO week that just closed, once, and leave each player their result
    (weekly/{board}/results/{uid} = {rank, tier, of, league}), ranked inside their league. Boards are UTC ISO weeks on the client too (rankBoard), so
    settling on Korean Monday would close the week 9 hours early. The app claims the reward through the core, once per board."""
    db = firestore.client()
    today = datetime.datetime.now(datetime.timezone.utc).date()
    last_week = today - datetime.timedelta(days=7)
    for board in (board_for(last_week), contest_board(last_week)):
        _settle(db, board)
    old = retention.old_day(today)
    for board in (board_for(old), contest_board(old)):
        retention.sweep(db, board)
    retention.sweep_feedback(db, datetime.datetime.now(datetime.timezone.utc))


def _settle(db, board: str) -> None:
    ref = db.collection('weekly').document(board)
    if (snap := ref.get()).exists and snap.to_dict().get('settled'):
        return
    docs = list(ref.collection('scores').order_by('rankKey', direction=firestore.Query.DESCENDING).stream())
    owners = {doc.id: doc.get('owner') for doc in ref.collection('daily').stream()}
    ranked = by_league([(doc.get('league') or 0, owners[doc.id]) for doc in docs if doc.id in owners])
    batch = db.batch()
    for n, (uid, league, rank, of) in enumerate(ranked, start=1):
        batch.set(ref.collection('results').document(uid), {'rank': rank, 'tier': tier(rank, of), 'of': of, 'league': league})
        if n % 400 == 0:
            batch.commit()
            batch = db.batch()
    # first places wear the crown on next week's ladder: weekly/{next}/champions/{league}
    following, scores = next_board(board), {doc.id: doc.to_dict() for doc in docs}
    for league, uid in crowns(ranked):
        batch.set(db.collection('weekly').document(following).collection('champions').document(f'{league:03d}'),
                  champion(following, uid, league, scores.get(rank_id(board, uid), {})))
    batch.set(ref, {'settled': True, 'players': len(ranked), 'at': firestore.SERVER_TIMESTAMP}, merge=True)
    batch.commit()
    print(f'settled {board}: {len(ranked)} players')
