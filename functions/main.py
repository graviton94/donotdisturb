"""Do Not Disturb! Cloud Functions (Blaze, Python). Deployed by .github/workflows/functions.yml.
Same login pattern as the sister app mint-and-friends.

- login(provider, token): checks a Kakao access token with Kakao and returns a Firebase custom token.
    uid = "kakao:<Kakao user id>". Only tokens issued to our Kakao app (KAKAO_APP_ID) pass; without that id nobody does.
- deleteAccount(): deletes the signed-in user's cloud save (users/{uid}) and the Firebase user (Play policy: in-app deletion).
"""
import datetime
import json
import os
import secrets
import time
import urllib.error
import urllib.request

import google.auth
from google.auth.transport.requests import AuthorizedSession

from firebase_admin import auth, firestore, initialize_app
from firebase_functions import https_fn, pubsub_fn, scheduler_fn
from play_billing import Billing, DAY_MS, Publisher, PublisherError, ReceiptError, SCOPE, account_key
from play_store import PlayStore
import growth_guard
import guard
import retention
from cloud_save import revision, valid_write, write_choice
from rank_replay import check_save, replay, replay_contest
from weekly_rank import (CHALLENGE_MS, board_for, rank_id, accept_attempt,
                         attempt_shape, checking, issue_run, open_run, reject_run, replay_reason, run_id_ok, season_score,
                         CONTEST_ATTEMPTS, CONTEST_MS, contest_board, contest_entry, contest_reason, contest_shape,
                         contest_week, rank_closed, reject_contest, by_league, face, league_key, tier, week_league, next_board, crowns, champion)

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
    db.collection('cloudSaveRecovery').document(uid).delete()
    growth_guard.forget(db, uid)
    owned_weeks = db.collection('weeklyRankOwners').document(uid).collection('weeks')
    for record in owned_weeks.stream():
        league_ref = db.collection('weekly').document(record.id)
        public_id = rank_id(record.id, uid)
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


def _billing():
    credentials, _ = google.auth.default(scopes=[SCOPE])
    return Billing(Publisher(AuthorizedSession(credentials)), PlayStore(firestore.client()),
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
    except (PublisherError, OSError):
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAVAILABLE, "Play verification unavailable") from None


@https_fn.on_call(**guard.options('verifyPlayPurchase', REGION))
@guard.guarded(https_fn, 'verifyPlayPurchase')
def verifyPlayPurchase(req: https_fn.CallableRequest) -> dict:
    return _billing_call(req, lambda service, uid, data: service.sync(
        data.get("productId"), data.get("purchaseToken"), uid))


@https_fn.on_call(**guard.options('finishPlayDelivery', REGION))
@guard.guarded(https_fn, 'finishPlayDelivery')
def finishPlayDelivery(req: https_fn.CallableRequest) -> dict:
    return _billing_call(req, lambda service, uid, data: service.delivered(
        data.get("productId"), data.get("purchaseToken"), uid, data.get("claimId")))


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


def _save_refs(req):
    if req.auth is None:
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAUTHENTICATED, "login required")
    db = firestore.client()
    uid = req.auth.uid
    return db, db.collection("users").document(uid), db.collection("cloudSaveRecovery").document(uid)


@https_fn.on_call(**guard.options('readCloudSave', REGION))
@guard.guarded(https_fn, 'readCloudSave')
def readCloudSave(req: https_fn.CallableRequest) -> dict:
    db, head, recovery = _save_refs(req)

    @firestore.transactional
    def load(tx):
        current = head.get(transaction=tx).to_dict() or {}
        previous = recovery.get(transaction=tx).to_dict() or {}
        return {"revision": revision(current), "save": current.get("save"), "previous": previous.get("save")}

    return load(db.transaction(read_only=True))


@https_fn.on_call(**guard.options('writeCloudSave', REGION))
@guard.guarded(https_fn, 'writeCloudSave')
def writeCloudSave(req: https_fn.CallableRequest) -> dict:
    db, head, recovery = _save_refs(req)
    if not valid_write(req.data):
        return {"ok": False, "reason": "invalid_payload"}
    raw, expected = req.data["save"], req.data["expectedRevision"]
    initial = head.get().to_dict() or {}
    if initial.get("save") == raw:
        return {"ok": True, "revision": revision(initial)}
    if revision(initial) != expected:
        return {"ok": False, "reason": "conflict", "revision": revision(initial)}
    try:
        checked = check_save(raw)
        old = initial.get("save")
        # Also check the current head: a damaged generation must not replace a valid recovery copy.
        previous = check_save(old) if isinstance(old, str) else None
    except (ValueError, OSError):
        raise https_fn.HttpsError(https_fn.FunctionsErrorCode.UNAVAILABLE, "save verification unavailable") from None
    if not checked or type(checked.get("level")) is not int:
        return {"ok": False, "reason": "unreadable"}
    next_revision = secrets.token_hex(16)

    @firestore.transactional
    def commit(tx):
        current = head.get(transaction=tx).to_dict() or {}
        choice = write_choice(current, expected, raw, bool(previous))
        if choice == "unchanged":
            return {"ok": True, "revision": revision(current)}
        if choice == "conflict":
            return {"ok": False, "reason": "conflict", "revision": revision(current)}
        if choice == "retain_head":
            tx.set(recovery, {"save": current["save"], "revision": revision(current)})
        tx.set(head, {"save": raw, "level": checked["level"], "revision": next_revision,
                      "savedAt": firestore.SERVER_TIMESTAMP})
        return {"ok": True, "revision": next_revision}

    return commit(db.transaction())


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
        held = week_league(old.get("league"), league)
        tx.set(private, {"days": daily, "owner": uid, "runs": runs, "league": held})
        if aside:
            return {"accepted": True, "points": payload["points"], "league": held, "held": True}
        tx.set(public, {"points": total, "days": days, "name": "#" + public_id[:6], "league": held,
                        "titleId": payload["titleId"], "face": face(result), "rankKey": league_key(held, key), "at": firestore.SERVER_TIMESTAMP})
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
        tx.set(private, {"runs": runs, **kept}, merge=True)
        if entry and not aside:
            tx.set(public, {**entry, "name": "#" + public_id[:6], "titleId": payload["titleId"], "at": firestore.SERVER_TIMESTAMP},
                   merge=True)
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
