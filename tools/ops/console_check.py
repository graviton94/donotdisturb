"""What the Firebase, Google Cloud and Play consoles are set to, read with the deploy service account.
Only reads: every call is a GET, a *.list or getIamPolicy. Prints states and counts, never keys, mails, ids or player data.
Usage: GOOGLE_APPLICATION_CREDENTIALS=sa.json python3 tools/ops/console_check.py"""
import json, os, pathlib
import google.auth
from google.auth.transport.requests import AuthorizedSession

ROOT = pathlib.Path(__file__).resolve().parents[2]
PKG = json.loads((ROOT / "tools/play/products.json").read_text())["package"]
creds, P = google.auth.default(scopes=["https://www.googleapis.com/auth/cloud-platform", "https://www.googleapis.com/auth/androidpublisher"])
web = AuthorizedSession(creds); me = "serviceAccount:" + creds.service_account_email


def get(url, body=None):
    """(answer, None) or (None, why). The why is only the HTTP code and Google's short status word."""
    try: r = web.post(url, json=body, timeout=30) if body is not None else web.get(url, timeout=30)
    except Exception as e: return None, type(e).__name__
    if r.ok: return r.json() if r.content else {}, None
    try: word = r.json()["error"].get("status", "")
    except Exception: word = ""
    off = "SERVICE_DISABLED" in r.text
    return None, f"{r.status_code} {word}{' (API off)' if off else ''}"


def say(name, answer, why, show):
    try: print(f"{name:<34} {'cannot read: ' + why if why else show(answer)}")
    except Exception as e: print(f"{name:<34} unexpected answer ({type(e).__name__})")


num = (get(f"https://cloudresourcemanager.googleapis.com/v1/projects/{P}")[0] or {}).get("projectNumber", "")
bill, why = get(f"https://cloudbilling.googleapis.com/v1/projects/{P}/billingInfo")
say("billing (Blaze)", bill, why, lambda a: "on" if a.get("billingEnabled") else "OFF")
acct = (bill or {}).get("billingAccountName", "")
if acct: say("budget alerts", *get(f"https://billingbudgets.googleapis.com/v1/{acct}/budgets"), lambda a: f"{len(a.get('budgets', []))} budgets")

say("APIs on", *get(f"https://serviceusage.googleapis.com/v1/projects/{P}/services?filter=state:ENABLED&pageSize=200"), lambda a: ", ".join(
    f"{k}={'yes' if any(s['config']['name'] == k + '.googleapis.com' for s in a.get('services', [])) else 'NO'}"
    for k in ("cloudfunctions", "run", "firestore", "cloudscheduler", "pubsub", "androidpublisher", "firebaseappcheck", "playintegrity", "identitytoolkit", "cloudbilling", "billingbudgets")))

base = f"https://identitytoolkit.googleapis.com/admin/v2/projects/{P}"
say("login: guest (anonymous)", *get(base + "/config"), lambda a: "on" if a.get("signIn", {}).get("anonymous", {}).get("enabled") else "OFF")
say("login: Google", *get(base + "/defaultSupportedIdpConfigs"), lambda a: next(("on" if c.get("enabled") else "OFF" for c in a.get("defaultSupportedIdpConfigs", []) if c["name"].endswith("google.com")), "not set up"))

say("Firestore", *get(f"https://firestore.googleapis.com/v1/projects/{P}/databases"), lambda a: "; ".join(
    f"{d['name'].split('/')[-1]} {d.get('locationId')} delete protection {d.get('deleteProtectionState', '?')[18:] or '?'} point-in-time {d.get('pointInTimeRecoveryEnablement', '?')[23:] or '?'}" for d in a.get("databases", [])))
say("Firestore backups", *get(f"https://firestore.googleapis.com/v1/projects/{P}/databases/(default)/backupSchedules"), lambda a: ", ".join("daily" if "dailyRecurrence" in b else "weekly" for b in a.get("backupSchedules", [])) or "NONE")

say("functions", *get(f"https://cloudfunctions.googleapis.com/v2/projects/{P}/locations/-/functions?pageSize=100"), lambda a: "; ".join(
    f"{f['name'].split('/')[-1]} {f.get('state')} {f.get('updateTime', '')[:10]}" for f in a.get("functions", [])) or "none")
say("Cloud Run services", *get(f"https://run.googleapis.com/v2/projects/{P}/locations/us-central1/services"), lambda a: ", ".join(s["name"].split("/")[-1] for s in a.get("services", [])) or "none")
say("scheduled jobs", *get(f"https://cloudscheduler.googleapis.com/v1/projects/{P}/locations/us-central1/jobs"), lambda a: ", ".join(f"{j['name'].split('/')[-1]} {j.get('state')}" for j in a.get("jobs", [])) or "none")
topics, why = get(f"https://pubsub.googleapis.com/v1/projects/{P}/topics")
say("refund notices topic", topics, why, lambda a: "there" if any(t["name"].endswith("/play-billing-rtdn") for t in a.get("topics", [])) else "NONE")
if topics and any(t["name"].endswith("/play-billing-rtdn") for t in topics.get("topics", [])):
    say("  Play may write to it", *get(f"https://pubsub.googleapis.com/v1/projects/{P}/topics/play-billing-rtdn:getIamPolicy"), lambda a: "yes" if any("google-play-developer-notifications" in m for b in a.get("bindings", []) for m in b["members"]) else "NO")

apps, why = get(f"https://firebase.googleapis.com/v1beta1/projects/{P}/androidApps")
say("Android app in Firebase", apps, why, lambda a: "right package" if any(x["packageName"] == PKG for x in a.get("apps", [])) else "NOT FOUND")
for x in (apps or {}).get("apps", []):
    if x["packageName"] != PKG: continue
    say("  signing keys registered", *get(f"https://firebase.googleapis.com/v1beta1/{x['name']}/sha"), lambda a: ", ".join(f"{sum(c.get('certType') == t for c in a.get('certificates', []))} {t}" for t in ("SHA_1", "SHA_256")))
    say("  App Check: Play Integrity", *get(f"https://firebaseappcheck.googleapis.com/v1/projects/{num or P}/apps/{x['appId']}/playIntegrityConfig"), lambda a: "registered")
say("App Check enforced on", *get(f"https://firebaseappcheck.googleapis.com/v1/projects/{num or P}/services"), lambda a: ", ".join(f"{s['name'].split('/')[-1]} {s.get('enforcementMode', 'OFF')}" for s in a.get("services", [])) or "nothing")

policy, why = get(f"https://cloudresourcemanager.googleapis.com/v1/projects/{P}:getIamPolicy", {})
roles = lambda who: sorted(b["role"] for b in (policy or {}).get("bindings", []) if who in b["members"])
say("deploy account roles", policy, why, lambda a: ", ".join(roles(me)) or "none on the project")
say("function account roles", policy, why, lambda a: ", ".join(roles(f"serviceAccount:{num}-compute@developer.gserviceaccount.com")) or "none on the project")

play = f"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/{PKG}"
say("Play: read orders and refunds", *get(play + "/purchases/voidedpurchases?maxResults=1"), lambda a: "allowed for the deploy account")
say("Play: one-time products", *get(play + "/oneTimeProducts"), lambda a: f"{sum(p['purchaseOptions'][0].get('state') == 'ACTIVE' for p in a.get('oneTimeProducts', []))} active of {len(a.get('oneTimeProducts', []))}")
say("Play: subscriptions", *get(play + "/subscriptions"), lambda a: f"{sum(s['basePlans'][0].get('state') == 'ACTIVE' for s in a.get('subscriptions', []))} active of {len(a.get('subscriptions', []))}")
