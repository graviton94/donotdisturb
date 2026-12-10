#!/usr/bin/env python3
"""Compress matched long-growth exports to the milestones used in the app effect review."""

import argparse
import csv
from pathlib import Path


MILESTONES = ("tier5", "tier6", "sync", "last_app")
DAILY_METRICS = ("cumulative_log10", "peak", "resets", "syncs")
REPORT_DAYS = (28, 56, 84)


def load_runs(specifications):
    arms = {}
    for specification in specifications:
        arm, directory = specification.split("=", 1)
        runs = arms.setdefault(arm, {})
        exports = sorted(Path(directory).glob("*.daily.csv"))
        if not exports:
            raise ValueError(f"No daily exports for {specification}")
        for file in exports:
            with file.open(newline="") as stream:
                days = list(csv.DictReader(stream))
            if [int(day["day"]) for day in days] != list(range(1, 85)):
                raise ValueError(f"Expected days 1 to 84 in {file}")
            with file.with_suffix("").with_suffix(".milestones.csv").open(newline="") as stream:
                milestones = {row["milestone"]: row["day"] for row in csv.DictReader(stream)}
            key = days[0]["profile"], int(days[0]["seed"])
            if key in runs:
                raise ValueError(f"Duplicate replay for {arm}: {key}")
            runs[key] = (milestones, days)
    return arms


def compare(arms):
    baseline = arms["Off"]
    for arm, runs in arms.items():
        for key, (milestones, days) in sorted(runs.items()):
            _, original = baseline[key]
            first_difference = next((row["day"] for row, base in zip(days, original) if row != base), "")
            yield (arm, *key, first_difference, *(milestones[field] for field in MILESTONES),
                   *(days[day - 1][field] for day in REPORT_DAYS for field in DAILY_METRICS))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("exports", nargs="+", help="arm=directory, repeated for each batch; use Off for controls")
    args = parser.parse_args()
    with args.output.open("w", newline="") as stream:
        writer = csv.writer(stream, lineterminator="\n")
        writer.writerow(("arm", "profile", "seed", "first_different_day", *MILESTONES,
                         *(f"day{day}_{field}" for day in REPORT_DAYS for field in DAILY_METRICS)))
        writer.writerows(compare(load_runs(args.exports)))


if __name__ == "__main__":
    main()
