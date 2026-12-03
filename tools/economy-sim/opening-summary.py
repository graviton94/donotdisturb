#!/usr/bin/env python3
"""Summarize first-ten-minute opening audit CSVs."""
import csv
import statistics
import sys
from collections import defaultdict


FIRST = dict(app="bought:", upgrade="upgrade:", level="level:", fever="fever:", card="card-bought:")
NEW = (*FIRST.values(), "card:", "assist:", "rank:", "early-rank:", "pro:", "unlock:", "slot:", "opening-reward:")


def quantiles(values):
    if not values:
        return []
    if len(values) == 1:
        return values * 3
    quantiles = statistics.quantiles(values, n=100, method="inclusive")
    return [round(quantiles[i], 1) for i in (9, 49, 89)]


def summarize(path):
    cases = defaultdict(list)
    with open(path, encoding="utf-8") as file:
        for row in csv.DictReader(file):
            elapsed = int(row["elapsed_ms"])
            if elapsed <= 600_000:
                cases[int(row["seed"])].append((elapsed, row["events"].split("|")))
    print(path, len(cases), "seeds")
    for name, prefix in FIRST.items():
        values = []
        for records in cases.values():
            time = next((t for t, events in records if any(event.startswith(prefix) for event in events)), None)
            if time is not None:
                values.append(time / 1_000)
        print(name, len(values), "p10/p50/p90:", quantiles(values))
    gaps = []
    for records in cases.values():
        rewards = [0, *(t for t, events in records if any(event.startswith(NEW) for event in events)), 600_000]
        gaps.append(max(b - a for a, b in zip(rewards, rewards[1:])) / 1_000)
    print("max gap per seed", "p10/p50/p90:", quantiles(gaps), "max:", max(gaps), "over 60 s:", sum(gap > 60 for gap in gaps))


if __name__ == "__main__":
    for path in sys.argv[1:]:
        summarize(path)
