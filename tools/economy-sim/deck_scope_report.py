"""Pair deck-scope candidate evidence with the same profiles and seeds."""

import argparse
import csv
from pathlib import Path
from statistics import median

ORDER = ("Free", "Ads", "Pass", "Spend30", "Spend100")


def read(path):
    with path.open(newline="") as handle:
        rows = list(csv.DictReader(handle))
    return {(r["profile"], r["seed"]): r for r in rows}


def num(row, key):
    fallbacks = {"tier5": "first_tier5", "tier6": "first_tier6"}
    text = row.get(key) or row.get(fallbacks.get(key, key))
    return float(text) if text else None


def display(seq):
    values = [x for x in seq if x is not None]
    return f"{median(values):.2f}" if values else "—"


def neighboring_order(rows, metric):
    counts = dict(faster=0, tied=0, inverted=0, bothMissing=0)
    for low, high in zip(ORDER, ORDER[1:]):
        for seed in sorted({k[1] for k in rows}):
            old = (low, seed)
            new = (high, seed)
            if old not in rows or new not in rows:
                continue
            a, b = num(rows[old], metric), num(rows[new], metric)
            if a is None and b is None:
                counts["bothMissing"] += 1
            elif b is None or (a is not None and b > a):
                counts["inverted"] += 1
            elif b == a:
                counts["tied"] += 1
            else:
                counts["faster"] += 1
    return counts


def compare(control, candidate):
    shared = sorted(control.keys() & candidate.keys())
    assert len(shared) == len(candidate), "Every candidate needs its paired control"
    initial = {k: control[k] for k in shared}
    print("| Profile | n | Tier 5 | Tier 6 | First sync | Last app hits | Lost / gained | Median paired log10 P | Median wall min |")
    print("|---|---:|---:|---:|---:|---:|---:|---:|---:|")
    for profile in ORDER:
        keys = [k for k in shared if k[0] == profile]
        if not keys:
            continue
        a, b = [initial[k] for k in keys], [candidate[k] for k in keys]
        vals = [f'{display(num(r,key) for r in a)} → {display(num(r,key) for r in b)}'
                for key in ("tier5", "tier6", "first_sync")]
        old = [r["last_app"] != "" for r in a]
        new = [r["last_app"] != "" for r in b]
        losses = sum(x and not y for x, y in zip(old, new))
        gains = sum(y and not x for x, y in zip(old, new))
        delta = display(num(y, "lifetime_p_log10") - num(x, "lifetime_p_log10") for x, y in zip(a, b))
        wall = f'{display(num(r,"wall_return_median_min") or num(r,"wall_active_minutes_median") for r in a)} → {display(num(r,"wall_return_median_min") for r in b)}'
        print(f"| {profile} | {len(keys)} | {' | '.join(vals)} | {sum(old)} → {sum(new)} | {losses} / {gains} | {delta} | {wall} |")
    for metric in ("tier5", "tier6", "last_app"):
        print(metric, neighboring_order(initial, metric), "->", neighboring_order(candidate, metric))
    print("scope purchases:", {k: sum(int(r.get(k, 0)) for r in candidate.values()) for k in
          ("all_purchases", "region_purchases", "synergy_purchases", "pre_reset_purchases")})
    print("deck scope median % (median of account medians):", display(num(r, "scope_gain_median_pct") for r in candidate.values()))


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("control", type=Path)
    p.add_argument("candidates", type=Path, nargs="+")
    args = p.parse_args()
    control = read(args.control)
    for item in args.candidates:
        print(f"\n## {item.stem}")
        compare(control, read(item))
