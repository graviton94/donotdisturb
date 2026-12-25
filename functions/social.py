"""Profiles, friends, invitations and the daily battery between friends (docs/platform/server-design.md 10장).

What one player can cost is bounded here, not on the phone:
- everything about a player is ONE document, social/{uid}, written by Functions only. Opening the friends screen is one read;
  friends' names and pictures are copies inside it, refreshed when they send a battery.
- every list has an end (friends, requests, blocks, codes tried), every text a length and an alphabet,
- every change counts against DAILY_CHANGES in that same document, so a new server instance does not forget it.
The functions below change plain dicts, so all rules are tested without Firestore. main.social wraps them in one transaction.
"""
import re
import secrets
import unicodedata

ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"   # no 0/O, 1/I: codes are read aloud
CODE = re.compile(f"[{ALPHABET}]{{8}}")
NAME = re.compile(r"[가-힣A-Za-z0-9]{2,10}")
PICTURE = re.compile(r"(app|miru):[a-z0-9_]{1,24}")
FREE_FRAME = re.compile(r"lv[0-9]{1,3}|ultra")
RANK_FRAMES = {"first": "rank_first", "top10": "rank_top10", "top100": "rank_top100"}

SLOTS, SLOTS_MOST = 10, 20      # one more for every friend who came by invitation
REQUESTS = 20                   # waiting on one player; more are refused, so nobody can flood a stranger
BLOCKS = 100
DAILY_CHANGES = 60              # an ordinary day is under 15
DAILY_CODES = 10                # codes typed a day, right or wrong
TAKE = 5                        # batteries a day one player may take, one from each friend
REQUEST_DAYS, NAME_DAYS, INVITE_DAYS = 14, 7, 14
INVITED_MOST, INVITED_LEVEL = 10, 10
HIDE_AFTER = 3                  # different players who reported the same name

# Compared without case, also inside longer names. The rest is what the report button is for.
STAFF = ("운영자", "관리자", "개발자", "고객센터", "미루공식", "admin", "official", "support", "staff", "google", "kakao")
RUDE = ("시발", "씨발", "병신", "개새끼", "새끼", "좆", "보지", "자지", "섹스", "강간", "니애미", "느금", "창녀", "걸레", "한남충", "김치녀",
        "fuck", "shit", "bitch", "cunt", "nigg", "fag", "rape", "porn", "sex", "nazi", "hitler")


def new_code():
    return "".join(secrets.choice(ALPHABET) for _ in range(8))


def clean_name(raw):
    """The name to store, or None."""
    name = unicodedata.normalize("NFC", raw).strip() if isinstance(raw, str) and len(raw) <= 40 else ""
    low = name.lower()
    return name if NAME.fullmatch(name) and not name.isdigit() and not any(w in low for w in STAFF + RUDE) else None


def new_player(code, day):
    return {"code": code, "made": day, "friends": {}, "requests": {}, "asked": {}, "blocked": [], "inbox": {}, "frames": []}


def today(doc, field, day):
    """The day counter `field`, started again on a new day."""
    held = doc.get(field) or {}
    if held.get("day") != day:
        held = {"day": day}
    doc[field] = held
    return held


def spend(doc, day):
    """False when this player has changed enough for today."""
    held = today(doc, "changes", day)
    held["n"] = held.get("n", 0) + 1
    return held["n"] <= DAILY_CHANGES


def slots(doc):
    return min(SLOTS_MOST, SLOTS + len(doc.get("invited", [])))


def card(uid, doc):
    """What a friend's document keeps of this player."""
    return {"uid": uid, "name": "" if doc.get("hidden") else doc.get("name", ""), "picture": doc.get("picture", ""), "frame": doc.get("frame", "")}


def tidy(doc, day):
    for box in ("requests", "asked"):
        doc[box] = {c: r for c, r in doc.get(box, {}).items() if day - r.get("day", 0) < REQUEST_DAYS}


def view(doc, day):
    """What the phone gets. Never a uid."""
    shown = lambda c, r: {"code": c, **{k: r.get(k, "") for k in ("name", "picture", "frame")}}
    sent = doc.get("sent") or {}
    given = sent.get("to", []) if sent.get("day") == day else []
    taken = doc.get("taken") or {}
    return {
        "ok": True, "day": day, "code": doc["code"], "name": doc.get("name", ""), "hidden": bool(doc.get("hidden")),
        "nameDays": max(0, NAME_DAYS - (day - doc["named"])) if "named" in doc and not doc.get("hidden") else 0,
        "picture": doc.get("picture", ""), "frame": doc.get("frame", ""), "frames": doc.get("frames", []), "slots": slots(doc),
        "friends": [{**shown(c, r), "sent": c in given, "gift": c in doc["inbox"]} for c, r in doc["friends"].items()],
        "requests": [shown(c, r) for c, r in doc["requests"].items()], "asked": len(doc["asked"]),
        "taken": {"day": taken.get("day", day), "n": taken.get("n", 0)}, "takeMost": TAKE,
        "invited": len(doc.get("invited", [])), "invitedMost": INVITED_MOST, "inviter": bool(doc.get("inviter")),
        "canInvite": not doc.get("inviter") and day - doc["made"] < INVITE_DAYS, "counted": bool(doc.get("counted")),
    }


def set_profile(doc, data, day):
    """None when done, else why not. Checks everything before it changes anything."""
    name, picture, frame = data.get("name"), data.get("picture"), data.get("frame")
    if name is not None and name != doc.get("name"):
        name = clean_name(name)
        if not name:
            return "name"
        if "named" in doc and not doc.get("hidden") and day - doc["named"] < NAME_DAYS:
            return "name_wait"
    if picture is not None and not PICTURE.fullmatch(picture):
        return "picture"
    if frame and not FREE_FRAME.fullmatch(frame) and frame not in doc.get("frames", []):
        return "frame"
    if name is not None and (name != doc.get("name") or doc.get("hidden")):
        if doc.get("hidden") and name == doc.get("name"):
            return "name"
        doc.update(name=name, named=day)
        doc.pop("hidden", None)
        doc.pop("reports", None)
    if picture is not None:
        doc["picture"] = picture
    if frame is not None:
        doc["frame"] = frame
    return None


def join(a_uid, a, b_uid, b):
    if len(a["friends"]) >= slots(a):
        return "full"
    if len(b["friends"]) >= slots(b):
        return "their_full"
    a["friends"][b["code"]], b["friends"][a["code"]] = card(b_uid, b), card(a_uid, a)
    for one, other in ((a, b), (b, a)):
        one["requests"].pop(other["code"], None)
        one["asked"].pop(other["code"], None)
    return None


def ask(uid, me, other_uid, other, day):
    """Someone who blocked this player looks like someone who has not answered."""
    if other_uid == uid:
        return "self"
    if other["code"] in me["friends"]:
        return "already"
    if other["code"] in me["requests"]:
        return join(uid, me, other_uid, other)
    if len(me["friends"]) >= slots(me):
        return "full"
    if len(me["asked"]) >= REQUESTS:
        return "many"
    if me["code"] not in other["blocked"]:
        if len(other["requests"]) >= REQUESTS:
            return "their_full"
        other["requests"][me["code"]] = {**card(uid, me), "day": day}
    me["asked"][other["code"]] = {"uid": other_uid, "day": day}
    if other["code"] in me["blocked"]:
        me["blocked"].remove(other["code"])
    return None


def part(me, code, other, block):
    """Unfriends or refuses `code`; `other` is None when that player is gone."""
    for one, theirs in ((me, code), (other, me["code"])):
        if one:
            for box in ("friends", "requests", "asked", "inbox"):
                one[box].pop(theirs, None)
    if block and code not in me["blocked"]:
        me["blocked"] = (me["blocked"] + [code])[-BLOCKS:]


def send(uid, me, others, day):
    """others: {code: document} of the friends still to get one today. Returns the codes whose documents changed."""
    held = today(me, "sent", day)
    to, changed = held.setdefault("to", []), []
    for code, doc in others.items():
        if code in to or code not in me["friends"] or me["code"] not in doc["friends"]:
            continue
        doc["friends"][me["code"]] = card(uid, me)
        doc["inbox"][me["code"]] = day      # one waits from each friend, however long they stay away
        to.append(code)
        changed.append(code)
    return changed


def take(me, day):
    """The phone gets today's total, not "n more": an answer that got lost is made up by the next one, and none counts twice."""
    held = today(me, "taken", day)
    room = TAKE - held.get("n", 0)
    now = [c for c in me["inbox"]][:max(0, room)]
    for code in now:
        del me["inbox"][code]
    held["n"] = held.get("n", 0) + len(now)
    return len(now)


def accept_invite(uid, me, other_uid, other, day):
    if me.get("inviter") or day - me["made"] >= INVITE_DAYS:
        return "invite_closed"
    if other_uid == uid or other.get("inviter") == uid:
        return "self"
    me["inviter"] = other_uid
    if other["code"] not in me["friends"] and me["code"] not in other["blocked"]:
        join(uid, me, other_uid, other)     # full lists only mean they do not become friends
    return None


def count_invite(me, inviter, level):
    """The one who invited is thanked once the new player has really played. True when the inviter's document changed."""
    if me.get("counted") or not me.get("inviter") or level < INVITED_LEVEL:
        return False
    me["counted"] = True
    if not inviter or me["code"] in inviter.get("invited", []) or len(inviter.get("invited", [])) >= INVITED_MOST:
        return False
    inviter["invited"] = inviter.get("invited", []) + [me["code"]]
    return True


def report(doc, who):
    """A name three different players reported disappears until its owner picks another. Only the name: nothing else is lost."""
    if not doc.get("name") or doc.get("hidden") or who in doc.get("reports", []):
        return False
    doc["reports"] = doc.get("reports", []) + [who]
    doc["hidden"] = len(doc["reports"]) >= HIDE_AFTER
    return True


def badge(doc):
    """The part of the profile a public board shows; nothing for a player who never chose a name."""
    doc = doc or {}
    return {k: v for k, v in (("nick", "" if doc.get("hidden") else doc.get("name", "")), ("picture", doc.get("picture", "")), ("frame", doc.get("frame", ""))) if v}
