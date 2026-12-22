"""Private Cloud Run client for the exact Kotlin challenge replay."""
import os

from google.auth.transport.requests import Request
from google.oauth2.id_token import fetch_id_token
import requests


def verify(path, **payload):
    endpoint = os.environ.get("RANK_VERIFIER_URL", "").rstrip("/")
    if not endpoint.startswith("https://"):
        raise ValueError("rank verifier is not configured")
    response = requests.post(
        endpoint + path,
        headers={"Authorization": "Bearer " + fetch_id_token(Request(), endpoint)},
        timeout=8, **payload,
    )
    if response.status_code == 422:
        return None
    response.raise_for_status()
    result = response.json()
    if not isinstance(result, dict):
        raise ValueError("invalid verifier response")
    return result


def replay(day, run):
    return verify("/verify", json={"utcDay": day, "moves": run["moves"], "build": run["build"], "edition": run["edition"]})


def replay_contest(week, run):
    return verify("/contest/verify",
                  json={"week": week, "moves": run["moves"], "build": run["build"], "edition": run["edition"]})


def check_save(raw):
    return verify("/save/check", data=raw.encode())
