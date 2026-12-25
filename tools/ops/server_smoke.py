"""One made-up player walks through the deployed server and is deleted again: guest account, purchase check, moving to a
signed-in account, friends, one contest run, the closed lists. Fails when any answer is not the expected one.
Usage: GOOGLE_APPLICATION_CREDENTIALS=sa.json python3 tools/ops/server_smoke.py   (needs google-auth, requests)"""
import base64, datetime, json, os, pathlib, sys, time
import google.auth
from google.auth import jwt
from google.auth.transport.requests import AuthorizedSession
import requests

ROOT = pathlib.Path(__file__).resolve().parents[2]
PKG = json.loads((ROOT / "tools/play/products.json").read_text())["package"]
REGION = os.environ.get("DND_REGION") or "us-central1"
creds, P = google.auth.default(scopes=["https://www.googleapis.com/auth/cloud-platform"])
admin = AuthorizedSession(creds)
bad = []


def check(name, ok, got):
    print(f"{'ok  ' if ok else 'FAIL'} {name}" + ("" if ok else f": {str(got)[:200]}"))
    if not ok: bad.append(name)


# the app's own public settings, so the calls look like the app's
fb = "https://firebase.googleapis.com/v1beta1/"
app = next(a for a in admin.get(f"{fb}projects/{P}/androidApps").json()["apps"] if a["packageName"] == PKG)
config = json.loads(base64.b64decode(admin.get(f"{fb}{app['name']}/config").json()["configFileContents"]))
KEY = next(c for c in config["client"] if c["client_info"]["android_client_info"]["package_name"] == PKG)["api_key"][0]["current_key"]
sha1 = next((c["shaHash"] for c in admin.get(f"{fb}{app['name']}/sha").json().get("certificates", []) if c["certType"] == "SHA_1"), "")
APP = {"X-Android-Package": PKG, "X-Android-Cert": sha1.upper()}


def account(path, **body):
    r = requests.post(f"https://identitytoolkit.googleapis.com/v1/accounts:{path}?key={KEY}", json={**body, "returnSecureToken": True}, headers=APP, timeout=30)
    return r.json() if r.ok else {"error": r.text[:200]}


def call(name, token, data=None):
    r = requests.post(f"https://{REGION}-{P}.cloudfunctions.net/{name}", json={"data": data}, headers={"Authorization": f"Bearer {token}"} if token else {}, timeout=70)
    try: body = r.json()
    except ValueError: body = "not our code: " + " ".join(r.text.split())[:150]   # the door in front of the function
    if isinstance(body, str): return r.status_code, {"why": body}
    return r.status_code, body.get("result", body.get("error", body))


def store(path, token=None, method="GET", **kw):
    return requests.request(method, f"https://firestore.googleapis.com/v1/projects/{P}/databases/(default)/documents/{path}",
                            headers={"Authorization": f"Bearer {token}"} if token else {}, timeout=30, **kw).status_code


now = int(time.time())
UID = f"smoke-{now}"
ticket = jwt.encode(creds.signer, {"iss": creds.service_account_email, "sub": creds.service_account_email, "uid": UID, "iat": now, "exp": now + 3600,
                                   "aud": "https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit"}).decode()
# a function made a moment ago can stay closed for a minute or two: wait until the newest ones let calls in
for name in ("verifyPlayPurchase", "adoptGuest", "social", "beginContest"):
    for _ in range(18):
        if "why" not in call(name, None)[1]: break
        time.sleep(10)
    else: check(f"{name} lets the app in", False, call(name, None))
guest, player = account("signUp"), account("signInWithCustomToken", token=ticket)
check("a guest account opens", "idToken" in guest, guest)
check("a signed-in account opens", "idToken" in player, player)
if bad: sys.exit(1)
g, t = guest["idToken"], player["idToken"]
try:
    receipt = {"productId": "data_100", "purchaseToken": "smoke-check-not-a-purchase"}
    code, got = call("verifyPlayPurchase", g, receipt)
    check("a made-up purchase is refused by Play itself", code == 200 and got.get("reason") in ("unknown_purchase", "invalid_token"), (code, got))
    code, got = call("verifyPlayPurchase", None, receipt)
    check("no account, no purchase check", code == 401 and "why" not in got, (code, got))
    code, got = call("playEntitlement", t)
    check("passes and refunds answer", code == 200 and got.get("revokedOneTimeClaims") == [], (code, got))
    code, got = call("adoptGuest", t, {"guest": guest["localId"]})
    check("the guest's purchases move over", code == 200 and got.get("ok"), (code, got))
    code, got = call("social", t, {"do": "home"})
    check("friends open", code == 200 and len(got.get("code", "")) == 8, (code, got))
    code, got = call("beginContest", t, {})
    if got.get("reason") == "week_closed": print("skip the contest: the week is closing")
    else:
        check("a contest run opens", code == 200 and got.get("ok"), (code, got))
        time.sleep(2)
        code, got = call("submitContest", t, {"runId": got.get("runId", ""), "points": 100, "titleId": "", "moves": [{"rowId": 1, "atMs": 900}], "build": "{}"})
        check("the verifier replays it and refuses a made-up deck", code == 200 and got.get("accepted") is False and "reason" in got, (code, got))
        print("     its reason:", got.get("reason"))
    year, week, _ = datetime.datetime.now(datetime.timezone.utc).date().isocalendar()
    board = f"weekly/{year}-W{week:02d}-C1"
    check("a ranking page may be read", store(f"{board}/tops/000") in (200, 404), store(f"{board}/tops/000"))
    check("the score list is closed", store(f"{board}/scores", t) == 403, store(f"{board}/scores", t))
    check("other saves are closed", store("users/someone-else", t) == 403, store("users/someone-else", t))
    check("receipts are closed", store("playReceipts/x", t) == 403, store("playReceipts/x", t))
finally:
    code, got = call("deleteAccount", t)
    check("the account deletes itself", code == 200, (code, got))
    check("nothing is left of it", account("lookup", idToken=t).get("users") is None, "still there")
sys.exit(bool(bad))
