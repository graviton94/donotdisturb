"""Print only the two aggregate counts used to audit a speed pass grant."""
import json
from pathlib import Path
import sys

rows = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
for product in ("Turbo", "Ultra"):
    row = next((r for r in rows if r.get("product") == product), {})
    granted = int(row.get("granted", 0))
    refused = int(row.get("refused", 0))
    print(f"::notice::{product} speed pass, last 14 UTC days: granted={granted}, refused={refused}")
