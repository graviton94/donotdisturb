"""Private Cloud Run client for the exact Kotlin challenge replay."""
import os

from google.auth.transport.requests import Request
from google.oauth2.id_token import fetch_id_token
import requests


def replay(day, moves):
    endpoint = os.environ.get("RANK_VERIFIER_URL", "").rstrip("/")
    if not endpoint.startswith("https://"):
        raise ValueError("rank verifier is not configured")
    response = requests.post(
        endpoint + "/verify",
        headers={"Authorization": "Bearer " + fetch_id_token(Request(), endpoint)},
        json={"utcDay": day, "moves": moves}, timeout=8,
    )
    if response.status_code == 422:
        return None
    response.raise_for_status()
    result = response.json()
    if not isinstance(result, dict):
        raise ValueError("invalid verifier response")
    return result
