"""The door of every callable: signed in, the right shape and size, not too often. App Check has one switch for all of them.

The limits live in this instance's memory, so they cost no Firestore write. They stop one player's loop, not a crowd:
the ceiling on what a crowd can cost is `instances` (server-design.md 7장). Refusals are logged once per caller and window.
"""
from collections import OrderedDict
from dataclasses import dataclass, field
import functools
from hashlib import sha256
import json
import os
import threading
import time

# Off until the app is registered under App Check in the console: then functions/.env gets ENFORCE_APP_CHECK=true.
APP_CHECK = os.environ.get("ENFORCE_APP_CHECK") == "true"


def text(most, least=1):
    return lambda v: isinstance(v, str) and least <= len(v) <= most


def number(most):
    return lambda v: type(v) is int and 0 <= v <= most


def rows(most):
    return lambda v: isinstance(v, list) and len(v) <= most


@dataclass(frozen=True)
class Door:
    a_minute: int
    an_hour: int
    fields: dict = field(default_factory=dict)
    optional: frozenset = frozenset()
    signed_in: bool = True
    max_bytes: int = 8_000
    instances: int = 3   # each answers up to 80 calls at once


def one_of(*names):
    return lambda v: v in names if isinstance(v, str) else False


RUN = {"runId": text(64), "points": number(1_000_000), "titleId": text(64, 0), "moves": rows(200), "build": text(48_000)}
RECEIPT = {"productId": text(64), "purchaseToken": text(4_096)}

DOORS = {
    # Nobody is signed in yet, so the address counts, and many phones can share one.
    "login": Door(300, 3_000, {"provider": text(16), "token": text(4_096)}, frozenset({"token"}), signed_in=False),
    "deleteAccount": Door(3, 6, instances=1),
    "verifyPlayPurchase": Door(20, 120, RECEIPT),
    "finishPlayDelivery": Door(20, 120, {**RECEIPT, "claimId": text(128)}),
    "playEntitlement": Door(10, 60),
    "readCloudSave": Door(6, 60),
    "writeCloudSave": Door(4, 60, {"save": text(900_000), "expectedRevision": lambda v: v is None or text(80)(v)}, max_bytes=2_000_000),
    # Two and three runs a day are open at most; the rest is a phone asking again.
    "beginWeeklyL1": Door(6, 30),
    "submitWeeklyL1": Door(10, 60, RUN, max_bytes=200_000),
    "beginContest": Door(6, 30),
    "submitContest": Door(10, 60, RUN, max_bytes=200_000),
    # Friends and profiles (social.py): one function, so two servers are the most they can ever keep busy.
    "social": Door(20, 120, {"do": one_of("home", "profile", "frames", "ask", "accept", "drop", "block", "report", "send", "take", "invite", "joined"),
                             "code": text(8, 8), "name": text(40), "picture": text(32), "frame": text(16, 0), "board": text(16), "id": text(64, 64)},
                   frozenset({"code", "name", "picture", "frame", "board", "id"}), max_bytes=2_000, instances=2),
    "sendFeedback": Door(2, 6, {"kind": one_of("bug", "idea", "pay", "other"), "text": text(300, 5), "level": number(100_000), "version": text(40)},
                         max_bytes=4_000, instances=1),
}


class Limiter:
    """Counts per caller in fixed windows; the oldest callers fall out first."""

    def __init__(self, clock=time.monotonic, most=20_000):
        self.clock, self.most, self.seen, self.lock = clock, most, OrderedDict(), threading.Lock()

    def over(self, key, limits):
        """0 while inside every (count, seconds) limit, else how many calls over the first broken one."""
        now, worst = self.clock(), 0
        with self.lock:
            for count, seconds in limits:
                slot = (key, seconds)
                start, used = self.seen.pop(slot, (now, 0))
                if now - start >= seconds:
                    start, used = now, 0
                self.seen[slot] = (start, used + 1)
                worst = worst or max(0, used + 1 - count)
            while len(self.seen) > self.most:
                self.seen.popitem(last=False)
        return worst


LIMITER = Limiter()


def shaped(door, data):
    if data is None:
        data = {}
    if not isinstance(data, dict) or not set(data) <= set(door.fields) or not set(door.fields) - set(data) <= door.optional:
        return False
    return all(door.fields[name](value) for name, value in data.items())


def refusal(name, uid, address, data, size, limiter=LIMITER):
    """None, or the error code this call gets."""
    door = DOORS[name]
    if door.signed_in and not uid:
        return "UNAUTHENTICATED"
    caller = uid or address or "?"
    over = limiter.over((name, caller), ((door.a_minute, 60), (door.an_hour, 3_600)))
    if over:
        if over == 1:   # one line per window: an alert counts these, and a loop must not fill the log
            print(json.dumps({"severity": "WARNING", "message": "guard: too many calls", "call": name,
                              "caller": sha256(caller.encode()).hexdigest()[:12]}))
        return "RESOURCE_EXHAUSTED"
    if (size or 0) > door.max_bytes or not shaped(door, data):
        return "INVALID_ARGUMENT"
    return None


def options(name, region):
    return {"region": region, "max_instances": DOORS[name].instances, "enforce_app_check": APP_CHECK}


def address_of(request):
    """The last address in the list: earlier ones are what the caller wrote. Only `login` counts by it, loosely."""
    return (request.headers.get("X-Forwarded-For") or "").split(",")[-1].strip()


def guarded(https_fn, name):
    """@https_fn.on_call(**options(name, REGION)) goes above this, the work below."""
    def wrap(work):
        @functools.wraps(work)
        def checked(req):
            uid = req.auth.uid if req.auth is not None else None
            code = refusal(name, uid, address_of(req.raw_request), req.data, req.raw_request.content_length)
            if code:
                raise https_fn.HttpsError(getattr(https_fn.FunctionsErrorCode, code), "refused")
            return work(req)
        return checked
    return wrap
