#!/usr/bin/env python3
"""Validate and publish just tuning_json, retaining Firebase's template history."""
import argparse
import json
import os
import re
import subprocess
import sys
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import Request, urlopen

DAY = 86_400_000
RULES = {
    "openingUpgradeScalePermille": {990, 1000},
    "veteranOfflinePercentDelta": range(-1, 2),
    "eventBonusScalePermille": range(900, 1101),
    "offlineMinimumMinutes": range(5, 16),
}
# The veteran campaigns and the Asia experiment are held in the operating calendar.
EVENTS = {"chain_week": 7 * DAY, "return_weekend": 2 * DAY}


MAX_GENERATION = 9_007_199_254_740_991


def valid_tuning(raw):
    if "\n" in raw.strip() or "\r" in raw.strip():
        raise ValueError("use one JSON line")
    value = json.loads(raw)
    if isinstance(value, dict) and "version" in value:
        generation = value.get("generation")
        if type(value["version"]) is not int or value["version"] != 2 or type(generation) is not int or not 1 <= generation <= MAX_GENERATION:
            raise ValueError("invalid tuning version or generation")
        if set(value) != {"version", "generation", "values"}:
            raise ValueError("publish a full snapshot of prior values to roll back")
        check_values(value["values"])
    else:
        check_values(value)
    return json.dumps(value, separators=(",", ":"))


def check_values(value):
    if not isinstance(value, dict) or set(value) - (set(RULES) | {"event", "schedule"}):
        raise ValueError("unknown tuning key")
    for key, allowed in RULES.items():
        if key in value and (type(value[key]) is not int or value[key] not in allowed):
            raise ValueError("out-of-range " + key)
    if "event" in value and "schedule" in value:
        raise ValueError("use event or schedule")
    schedule = value.get("schedule", [value["event"]] if "event" in value else [])
    if not isinstance(schedule, list) or len(schedule) > 8:
        raise ValueError("schedule needs up to 8 windows")
    spans = []
    for window in schedule:
        if not isinstance(window, dict) or set(window) != {"id", "startAt", "endAt"}:
            raise ValueError("invalid event window")
        campaign, start, end = window["id"], window["startAt"], window["endAt"]
        if not isinstance(campaign, str) or campaign not in EVENTS:
            raise ValueError("campaign held or unknown")
        if type(start) is not int or type(end) is not int or not 0 <= start < end <= 8_640_000_000_000_000:
            raise ValueError("event dates must be UTC epoch milliseconds")
        if end - start > EVENTS[campaign]:
            raise ValueError("event window exceeds its maximum duration")
        spans.append((start, end))
    spans.sort()
    if any(a[1] > b[0] for a, b in zip(spans, spans[1:])):
        raise ValueError("event windows must not overlap")


def prepare_tuning(raw, current, restoring=False):
    candidate = json.loads(valid_tuning(raw))
    active = json.loads(valid_tuning(current))
    current_generation = active.get("generation", 0)
    if not current_generation:
        return valid_tuning(raw)
    if restoring:
        restored_values = candidate.get("values", candidate)
        return valid_tuning(json.dumps({
            "version": 2, "generation": current_generation + 1, "values": restored_values,
        }))
    if candidate.get("generation", 0) <= current_generation:
        raise ValueError("increase the tuning generation")
    return valid_tuning(raw)


def parameter(template):
    for parameters in [template.get("parameters", {}), *(
        v.get("parameters", {}) for v in template.get("parameterGroups", {}).values()
    )]:
        result = parameters.get("tuning_json")
        if result is not None:
            if result.get("valueType") != "JSON":
                raise ValueError("tuning_json must be the Firebase JSON type")
            return result
    raise ValueError("tuning_json is missing")


def publish(project, raw, restore_version=None, dry_run=False):
    if not re.fullmatch(r"[a-z][a-z0-9-]{4,28}[a-z0-9]", project):
        raise ValueError("project ID missing or invalid")
    if (bool(raw) == bool(restore_version)) or (restore_version is not None and restore_version < 1):
        raise ValueError("supply tuning_json or a restore version")
    token = subprocess.check_output(["gcloud", "auth", "print-access-token"], text=True).strip()
    base = f"https://firebaseremoteconfig.googleapis.com/v1/projects/{project}/remoteConfig"

    def api(method, query=None, payload=None, match=None):
        url = base + ("?" + urlencode(query) if query else "")
        headers = {"Authorization": "Bearer " + token, "Accept-Encoding": "gzip"}
        if match:
            headers.update({"If-Match": match, "Content-Type": "application/json; charset=utf-8"})
        body = json.dumps(payload).encode() if payload is not None else None
        with urlopen(Request(url, method=method, headers=headers, data=body), timeout=30) as response:
            import gzip
            content = response.read()
            if response.headers.get("Content-Encoding") == "gzip":
                content = gzip.decompress(content)
            return json.loads(content) if content else {}, response.headers.get("ETag")

    current, etag = api("GET")
    if not etag:
        raise ValueError("Firebase did not return an ETag")
    previous = current.get("version", {}).get("versionNumber", "?")
    if restore_version:
        old, _ = api("GET", {"version_number": restore_version})
        raw = parameter(old)["defaultValue"]["value"]
    target = parameter(current)
    updated = prepare_tuning(raw, target["defaultValue"]["value"], bool(restore_version))
    if target.get("conditionalValues"):
        raise ValueError("tuning_json has conditional overrides; review those before changing the shared window")
    target["defaultValue"] = {"value": updated}
    api("PUT", {"validate_only": "true"}, current, etag)
    if dry_run:
        return previous, None
    result, _ = api("PUT", payload=current, match=etag)
    return previous, result.get("version", {}).get("versionNumber", "?")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--project", required=True)
    parser.add_argument("--validate-only", action="store_true")
    parser.add_argument("--dry-run", action="store_true")
    parser.add_argument("--restore-version", type=int)
    args = parser.parse_args()
    raw = os.environ.get("TUNING_JSON", "").strip()
    try:
        if args.validate_only:
            valid_tuning(raw)
            print("tuning_json validation passed")
        else:
            previous, version = publish(args.project, raw, args.restore_version, args.dry_run)
            print(f"Previous version {previous}. " + (f"Published version {version}." if version else "Validation passed."))
    except (ValueError, KeyError, OSError, subprocess.SubprocessError) as error:
        message = f"Firebase HTTP {error.code}" if isinstance(error, HTTPError) else (
            str(error) if isinstance(error, (ValueError, KeyError)) else type(error).__name__)
        print(f"Remote Config action failed. {message}", file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
