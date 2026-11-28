#!/usr/bin/env python3
"""Summarize checkpoints, measured prestige cadence and seven-day event rebound."""
import argparse
import csv
from pathlib import Path

WINDOWS = {"clean_relay": (92, 98), "quiet_inbox": (113, 119),
           "mixed_desk": (134, 140), "burst_workshop": (155, 161)}


def read(path):
    with path.open(newline="") as handle:
        return list(csv.DictReader(handle))


def percentile(values, p):
    if not values:
        return None
    values = sorted(float(v) for v in values)
    index = (len(values) - 1) * p
    lo = int(index)
    hi = min(lo + 1, len(values) - 1)
    return round(values[lo] + (values[hi] - values[lo]) * (index - lo), 2)


def write(path, headers, values):
    with path.open("w", newline="") as handle:
        stream = csv.writer(handle, lineterminator="\n")
        stream.writerow(headers)
        stream.writerows(values)


def checkpoints(path, out):
    milestones = []
    cadence = []
    goals = []
    for file in sorted(path.glob("*.daily.csv")):
        daily = read(file)
        if not daily:
            continue
        profile, seed = daily[0]["profile"], daily[0]["seed"]
        runs = read(file.with_name(file.name.replace(".daily.", ".prestige.")))
        gaps = read(file.with_name(file.name.replace(".daily.", ".goals.")))
        for day in (84, 168, 365, 1095):
            if len(daily) < day:
                continue
            row = daily[day - 1]
            last30 = daily[day - 28:day]
            milestones.append([profile, seed, day, row["peak"], row["app_rank"], row["achievement_rank"], row["digits"],
                               row["resets"], row["syncs"], row["lifetime_gb"],
                               round((float(row["cumulative_log10"]) - float(daily[day - 29]["cumulative_log10"])) / 28, 5),
                               sum(float(b["cumulative_log10"]) - float(a["cumulative_log10"]) < .001
                                   for a, b in zip(daily[day - 29:day - 1], last30)),
                               max(int(r["days_since_new_digit"]) for r in last30)])
            for kind in ("reset", "sync"):
                series = [r["interval_active_minutes"] for r in runs
                          if r["kind"] == kind and day - 28 < float(r["day"]) <= day and r["interval_active_minutes"]]
                cadence.append([profile, seed, day, kind, len(series), percentile(series, .5), percentile(series, .9)])
            for axis in sorted({g["axis"] for g in gaps}):
                values = [g["interval_minutes"] for g in gaps if g["axis"] == axis and
                          float(g["time_minutes"]) <= (day * 60 if axis == "appUpgrade" else day * 1440)]
                goals.append([profile, seed, day, axis, len(values), percentile(values, .5), percentile(values, .9)])
    write(out / "checkpoints.csv", ["profile", "seed", "day", "highest", "current_max_app_rank", "achievement_rank",
          "p_digits", "resets", "syncs", "lifetime_gb", "last_28_daily_log10_gain", "last_28_near_flat_days",
          "last_28_longest_digit_gap"], milestones)
    write(out / "cadence.csv", ["profile", "seed", "day", "kind", "pairs", "p50_active_minutes", "p90_active_minutes"], cadence)
    write(out / "goal-times.csv", ["profile", "seed", "day", "axis", "pairs", "p50_minutes", "p90_minutes"], goals)


def events(control, treatment, out):
    rows = []
    for file in sorted(treatment.glob("*.daily.csv")):
        left = read(control / file.name)
        right = read(file)
        for event, (start, end) in WINDOWS.items():
            if min(len(left), len(right)) < end + 7:
                continue
            payout = sum(int(r["event_p"]) for r in right[start-1:end])
            post = sum(int(r["event_p"]) for r in right[end:end+7])
            before_diff = float(right[start-2]["cumulative_log10"]) - float(left[start-2]["cumulative_log10"])
            end_diff = float(right[end-1]["cumulative_log10"]) - float(left[end-1]["cumulative_log10"])
            post_diff = float(right[end+6]["cumulative_log10"]) - float(left[end+6]["cumulative_log10"])
            rows.append([right[0]["profile"], right[0]["seed"], event, start, end, payout, post,
                         round(end_diff - before_diff, 5), round(post_diff - end_diff, 5)])
    write(out / "event-pairs.csv", ["profile", "seed", "event", "start", "end", "event_p", "post_event_p",
          "weekly_log10_relative_gain", "following_week_log10_rebound"], rows)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("control", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--treatment", type=Path)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    checkpoints(args.control, args.output)
    if args.treatment:
        events(args.control, args.treatment, args.output)


if __name__ == "__main__":
    main()
