#!/usr/bin/env python3
import csv
import json
import math
import statistics as stats
import sys
from collections import Counter, defaultdict
from pathlib import Path


def rows(path):
    with path.open() as file:
        return list(csv.DictReader(file))


def percentile(values, q):
    return stats.quantiles(values, n=100, method="inclusive")[round(q * 100) - 1] if len(values) > 1 else next(iter(values), None)


def logbig(value):
    return math.log10(int(value[:15])) + max(len(value) - 15, 0)


def rounded(value, digits):
    return round(value, digits) if math.isfinite(value) else None


def rank_checks(step_file):
    steps = [r for r in rows(step_file) if r["log10_gain"]]
    grouped = defaultdict(list)
    for r in steps:
        grouped[r["rank"]].append((r["item"], logbig(r["next_cost"]), float(r["log10_gain"])))
    dominated = Counter()
    tested = Counter()
    residuals = []
    for choices in grouped.values():
        for item, price, gain in choices:
            peers = [(p, g) for other, p, g in choices if other != item and abs(p - price) <= 1]
            if peers:
                tested[item] += 1
                dominated[item] += any(p <= price and g >= gain and (p < price or g > gain) for p, g in peers)
        fit = stats.linear_regression([p for _, p, _ in choices], [g for _, _, g in choices])
        errors = [g - fit.intercept - fit.slope * p for _, p, g in choices]
        # Six-decimal fixed-point affinity can make a perfect fit look like a sigma outlier.
        sigma = max(1e-6, stats.pstdev(errors))
        residuals.extend(abs(e) / sigma for e in errors)
    return {item: tested[item] for item in sorted(tested) if tested[item] == dominated[item]}, max(residuals, default=None)


def distribution(values):
    return {"n": len(values), "p10": percentile(values, .1), "median": percentile(values, .5),
            "p90": percentile(values, .9), "min": min(values, default=None), "max": max(values, default=None)}


def in_band(value, bounds):
    return value is not None and bounds[0] <= value <= bounds[1]


def prestige_metrics(directory, bands):
    profiles = {}
    invalid_syncs = 0
    sync_count = 0
    first_band = bands["first_sync_days"]
    repeat_band = bands["repeat_sync_days"]
    for path in sorted(directory.glob("*.prestige.csv")):
        events = rows(path)
        run_rows = rows(path.with_name(path.name.replace(".prestige.csv", ".rhythm.csv")))
        profile, seed = path.name.removesuffix(".prestige.csv").split("-")
        result = profiles.setdefault(profile, {"players": {}, "stages": defaultdict(list), "dotCounts": Counter(),
            "dotMinutes": [], "unexpectedDotAfterPrestige": 0, "repeatSyncDays": [],
            "replays": [], "advancing": 0, "pairs": 0, "bigWallCrossings": 0, "bigWallPairs": 0})
        resets = [r for r in events if r["kind"] == "reset"]
        syncs = [r for r in events if r["kind"] == "sync"]
        sync_count += len(syncs)
        for row in syncs:
            file_yield = row["cycle_file_yield_delta_permille"]
            level_delta = row["cycle_level_delta"]
            invalid_syncs += (int(row["resets_in_cycle"]) < bands["sync_min_resets"] or not file_yield or
                              int(file_yield) > bands["sync_max_file_yield_delta_permille"] or not level_delta or
                              int(level_delta) > bands["sync_max_level_delta"])
        first_sync = float(syncs[0]["day"]) if syncs else None
        intervals = [float(r["interval_days"]) for r in syncs[1:]]
        result["players"][seed] = {"firstSyncDay": first_sync, "repeatSyncDays": distribution(intervals)}
        result["repeatSyncDays"].extend(intervals)
        for ordinal, row in enumerate(resets, 1):
            stage = "early" if ordinal <= 4 else "middle" if ordinal <= 12 else "late"
            result["stages"][stage].append(float(row["run_active_minutes"]))
            if int(row["previous_wall_level"]) == 0:
                continue
            result["pairs"] += 1
            result["advancing"] += int(row["level"]) - int(row["previous_wall_level"]) >= bands["next_peak_min_delta"]
            if row["wall_replay_ratio"]:
                result["replays"].append(float(row["wall_replay_ratio"]))
        after_sync = False
        for row in events:
            if row["kind"] == "sync":
                after_sync = True
            elif after_sync:
                after_sync = False
                result["bigWallPairs"] += 1
                result["bigWallCrossings"] += int(row["level"]) - int(row["previous_big_wall_level"]) >= bands["post_sync_first_peak_min_delta"]
        for row in run_rows:
            result["dotCounts"][int(row["dot_rises"])] += 1
            if row["first_dot_wall_minutes"]:
                result["dotMinutes"].append(float(row["first_dot_wall_minutes"]))
            result["unexpectedDotAfterPrestige"] += row["dot_after_prestige"] == "true"
    for result in profiles.values():
        result["stages"] = {stage: distribution(result["stages"][stage]) for stage in ("early", "middle", "late")}
        result["factoryPassing"] = all(in_band(result["stages"][stage]["median"], limit)
                                        for stage, limit in bands["reset_stage_median_minutes"].items())
        result["syncPassing"] = all(
            in_band(player["firstSyncDay"], first_band) and
            in_band(player["repeatSyncDays"]["median"], repeat_band) and
            player["repeatSyncDays"]["min"] >= repeat_band[0]
            for player in result["players"].values())
        intervals = result["repeatSyncDays"]
        result["repeatInBand"] = sum(in_band(i, repeat_band) for i in intervals)
        result["repeatSyncDays"] = distribution(intervals)
        result["dotMinutes"] = distribution(result["dotMinutes"])
        result["dotPassing"] = (result["unexpectedDotAfterPrestige"] == 0 and
                                all(n <= 1 for n in result["dotCounts"]))
        ratios = result.pop("replays")
        result["replayMedian"] = distribution(ratios)["median"]
        result["replayInBand"] = sum(in_band(x, bands["wall_replay_ratio"]) for x in ratios)
    return {"passing": bool(profiles and sync_count) and invalid_syncs == 0 and
            all(r["factoryPassing"] and r["syncPassing"] and r["dotPassing"] for r in profiles.values()),
            "syncs": sync_count, "invalidSyncs": invalid_syncs, "profiles": profiles}


def evaluate(out, goals):
    targets = {g["id"]: g["target_range"] for g in goals}
    def inside(key, value):
        lo, hi = targets[key]
        return value is not None and lo <= value <= hi

    dead, worst = rank_checks(out / "steps.csv")
    with (out / "dead-upgrades.csv").open("w") as file:
        writer = csv.writer(file, lineterminator="\n")
        writer.writerow(("item", "sampled_comparable_ranks"))
        writer.writerows(dead.items())
    normal = sorted((out / "normal").glob("*.daily.csv"))
    data = {p.name: {int(r["day"]): r for r in rows(p)} for p in normal}
    last = [d[90] for d in data.values()]
    logs = [float(d[day]["cumulative_log10"]) for d in data.values() for day in (30, 90)]
    if any(x > targets["finite_growth"][1] for x in logs):
        print("ln(P) > 1e8", file=sys.stderr)
    cadence = defaultdict(list)
    for file in (out / "normal").glob("*.prestige.csv"):
        for r in rows(file):
            if r["interval_days"]:
                cadence[r["kind"]].append(float(r["interval_active_minutes"]))
    gaps = [float(r["interval_minutes"]) for f in (out / "normal").glob("*.goals.csv") for r in rows(f) if r["axis"] == "appUpgrade"]
    max_gap = max(gaps, default=None)
    bands = targets["prestige_cadence"]
    wall_report = prestige_metrics(out / "normal", bands)
    purchase = Counter()
    for f in (out / "normal").glob("*.purchases.csv"):
        for r in rows(f):
            purchase[r["currency"]] += int(r["count"])

    ratios, samples = {}, {}
    for key in ("reset", "lv60"):
        def times(case):
            return [float(r["day"]) if r["day"] else math.inf
                    for f in sorted((out / case).glob("*.milestones.csv")) for r in rows(f) if r["milestone"] == key]
        casual, hard = times("cheap"), times("payback")
        samples[key] = [len(casual), len(hard)]
        a, b = percentile(casual, .95), stats.median(hard) if hard else None
        ratios[key] = a / b if a is not None and b and math.isfinite(a) and math.isfinite(b) else None

    shocks, shocked_growth = [], []
    for f in (out / "shock").glob("*.daily.csv"):
        days = rows(f)
        d = data[f.name]
        shocks.append(float(days[-1]["cumulative_log10"]) - float(d[90]["cumulative_log10"]))
        shocked_growth.append(float(days[-1]["cumulative_log10"]) > float(days[-29]["cumulative_log10"]))
    base = float(data["Free-1.daily.csv"][30]["cumulative_log10"])
    elastic = {}
    for test in sorted(out.glob("elastic-*")):
        x = float(rows(test / "Free-1.daily.csv")[-1]["cumulative_log10"])
        name = test.name.removeprefix("elastic-")
        initial = {"manualIncomePermille": 7000, "passiveYieldPermille": 62, "levelRatioPermille": 2330}[name]
        elastic[name] = round((x - base) * initial / ((initial + 50) // 100) / 100, 3)
    coverage = all(min(n) >= 5 for n in samples.values())
    checks = [inside("dead_upgrades", len(dead)), inside("roi_residual", worst),
              wall_report["passing"],
              bool(logs) and all(inside("finite_growth", x) for x in logs),
              coverage and all(inside("accessibility", v) for v in ratios.values()),
              bool(shocks) and all(inside("source_shock", x) for x in shocks) and all(shocked_growth)]
    report = {
        "passes": dict(zip((g["id"] for g in goals), checks)),
        "runs": len(normal), "resets": sum(int(x["resets"]) for x in last), "syncs": sum(int(x["syncs"]) for x in last),
        "logP90": [rounded(min(float(x["cumulative_log10"]) for x in last), 3), rounded(max(float(x["cumulative_log10"]) for x in last), 3)],
        "cadence": {k: [round(percentile(v, q), 2) for q in (.1, .5, .9)] for k, v in cadence.items()},
        "maxStall": round(max_gap, 2) if max_gap is not None else None,
        "walls": wall_report,
        "dead": len(dead), "roiZMax": round(worst, 3) if worst is not None else None,
        "buyShare": {k: round(n / purchase.total(), 4) for k, n in purchase.items()} if purchase else {},
        "access": {k: round(v, 3) if v is not None else None for k, v in ratios.items()},
        "accessN": samples, "shockDigits": [rounded(n, 3) for n in shocks], "elastic": elastic,
        "coverage": "P rank quote dominance only",
    }
    return report


if __name__ == "__main__":
    if sys.argv[1] == "--ranks":
        dead, worst = rank_checks(Path(sys.argv[2]))
        print(json.dumps({"dead": dead, "maxAbsZ": worst}, separators=(",", ":")))
        sys.exit()
    if sys.argv[1] == "--rhythm":
        parameters = json.loads(Path(sys.argv[3]).read_text())
        bands = next(g["target_range"] for g in parameters if g["id"] == "prestige_cadence").copy()
        if len(sys.argv) > 4:
            bands["sync_min_resets"] = int(sys.argv[4])
        print(json.dumps(prestige_metrics(Path(sys.argv[2]), bands), separators=(",", ":")))
        sys.exit()
    output = Path(sys.argv[1])
    goals = json.loads(Path(sys.argv[2]).read_text())
    result = json.dumps(evaluate(output, goals), ensure_ascii=False, allow_nan=False, separators=(",", ":"))
    (output / "summary.json").write_text(result + "\n")
    print(result)
