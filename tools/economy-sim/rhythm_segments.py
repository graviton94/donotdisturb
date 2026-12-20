"""Break down the same hint trajectory by stage, including the simple policy's opportunity cost."""
import csv
import sys
from collections import Counter
from pathlib import Path
from statistics import median

out = csv.writer(sys.stdout, lineterminator="\n")
out.writerow("trial,stage,swipes,seedsWithBonus,bonuses,notes,medianPeakCombo,samples,visibleHintPct,visibleBestPct,chain3Pct".split(","))
for source in sys.argv[1:]:
    path = Path(source)
    def key(row):
        return row["seed"], row["step"]
    with path.open() as src:
        samples = list(csv.DictReader(src))
    with path.with_name(path.stem+"-moves.csv").open() as src:
        moves = {key(row):row for row in csv.DictReader(src)}
    for stage in ["-","forecast_hunt","spam_rush"]:
        group = [r for r in moves.values() if r["stage"] == stage]
        if not group:
            continue
        sample = [r for r in samples if moves[key(r)]["stage"] == stage]
        hits = Counter(r["seed"] for r in group if int(r["bonus"]))
        peaks = {}
        for row in group:
            peaks[row["seed"]] = max(peaks.get(row["seed"],0),int(row["combo"]))
        def share(denom):
            return round(100*sum(int(r["visible"]) for r in sample)/sum(int(r[denom]) for r in sample),2)
        out.writerow([path.stem,stage,len(group),len(hits),sum(hits.values()),
                      sum(r["note"]=="true" for r in group),median(peaks.values()),len(sample),
                      share("oracle"),share("max_p"),round(100*sum(int(r["oracle_chain"])>=3 for r in sample)/len(sample),2)])
