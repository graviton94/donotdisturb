"""Print the X5 candidate matrix only. No adb, build or workflow invocation."""
import json
from pathlib import Path


def plan():
    root = Path(__file__).resolve().parents[1]
    workflow = (root / ".github/workflows/android.yml").read_text()
    smoke = workflow.split("\n  smoke:", 1)[1].split("\n  fresh-touch:", 1)[0]
    command = "python3 scripts/android-smoke.py build/apk/app-debug.apk build/balance-fixture.json"
    for part in ("scripts/android-smoke.py", "build/apk/app-debug.apk",
                 "build/balance-fixture.json", "SMOKE_PLAYWRIGHT", "google_apis", "x86_64"):
        if part not in smoke:
            raise ValueError(f"Review smoke inputs after workflow change: {part}")
    return {"include": [
        {"api": api, "arch": "x86_64", "target": "google_apis", "profile": "pixel_4",
         "fresh": True, "artifact": f"smoke-{api}", "command": command,
         "focus": focus}
        for api, focus in [(26, "cold start, legacy save migration, restart"),
                           (33, "notification permission denied, background return"),
                           (36, "edge-to-edge touch, restart, offline timer")]
    ]}


if __name__ == "__main__":
    print(json.dumps(plan(), indent=2))
