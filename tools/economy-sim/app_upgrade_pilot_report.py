"""Summarize matching app upgrade pilot CSV batches."""

import argparse
import csv
from collections import Counter
from pathlib import Path
from statistics import median

PROFILES = ("Free", "Ads", "Pass", "Spend30", "Spend100")


def read(path):
    with path.open(newline="") as handle:
        return list(csv.DictReader(handle))


def middle(rows, key):
    values = [float(row[key]) for row in rows if row.get(key)]
    return "—" if not values else f"{median(values):.2f}"


def sum_field(rows, key):
    return sum(int(row.get(key, 0) or 0) for row in rows)


def progress_labels(folder, progress):
    for name in dict.fromkeys(row["profile"] for row in progress):
        rows = [row for row in progress if row["profile"] == name]
        print("|", " | ".join(map(str, (folder.name, name, len(rows), middle(rows, "first_tier5"),
              middle(rows, "first_tier6"), middle(rows, "first_sync"), middle(rows, "last_app"),
              sum(bool(row["last_app"]) for row in rows), middle(rows, "lifetime_p_log10")))), "|")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("data", type=Path)
    args = parser.parse_args()
    batches = {folder: read(folder / "progress.csv") for folder in sorted(args.data.iterdir())
               if (folder / "progress.csv").is_file()}
    if not batches:
        raise SystemExit("No completed batches")
    print("| run | profile | n | tier5 | tier6 | sync | last app | app hits | log10 P |")
    print("|---|---|---:|---:|---:|---:|---:|---:|---:|")
    for folder, rows in batches.items():
        progress_labels(folder, rows)

    print("\n| run | metric | faster | tied | slower | both missing |")
    print("|---|---|---:|---:|---:|---:|")
    for folder, rows in batches.items():
        lookup = {(row["profile"], row["seed"]): row for row in rows}
        seeds = sorted({row["seed"] for row in rows})
        for metric in ("first_tier5", "first_tier6", "last_app"):
            order = Counter()
            for lower, higher in zip(PROFILES, PROFILES[1:]):
                for seed in seeds:
                    if (lower, seed) not in lookup or (higher, seed) not in lookup:
                        continue
                    left, right = lookup[lower, seed][metric], lookup[higher, seed][metric]
                    if not left and not right:
                        order["both missing"] += 1
                        continue
                    cheaper = float(left or "inf")
                    pricier = float(right or "inf")
                    order["faster" if pricier < cheaper else "slower" if pricier > cheaper else "tied"] += 1
            print("|", folder.name, "|", metric, "|", " | ".join(str(order[k]) for k in ("faster", "tied", "slower", "both missing")), "|")

    print("\n| run | phase | purchases | median of account p50 (s) | median of account p90 (s) | in band | >10 min |")
    print("|---|---|---:|---:|---:|---:|---:|")
    for folder in batches:
        waits = read(folder / "waits.csv")
        for phase in ("pre-sync", "post-sync"):
            rows = [row for row in waits if row["phase"] == phase]
            total = sum_field(rows, "count")
            if total:
                ratio = sum_field(rows, "in_target_band") / total
                blocked = sum_field(rows, "over_10_minutes") / total
                print("|", " | ".join(map(str, (folder.name, phase, total, middle(rows, "p50_seconds"),
                      middle(rows, "p90_seconds"), f"{ratio:.2%}", f"{blocked:.2%}"))), "|")

    for folder in batches:
        scopes = Counter()
        for row in read(folder / "scopes.csv"):
            scopes[row["shape_and_winner"]] += int(row["quotes"])
        if scopes:
            print(folder.name, dict(sorted(scopes.items())))

    print("\n| run | phase | observed positive purchase gaps | median of account gap p90 (s) | >10 min |")
    print("|---|---|---:|---:|---:|")
    for folder in batches:
        waits = read(folder / "waits.csv")
        for phase in ("pre-sync", "post-sync"):
            rows = [row for row in waits if row["phase"] == phase]
            total = sum_field(rows, "observed_batch_gaps")
            if total:
                over = sum_field(rows, "observed_gaps_over_10_minutes")
                print("|", folder.name, "|", phase, "|", total, "|", middle(rows, "observed_gap_p90_seconds"), "|", f"{over/total:.2%}", "|")
    print("\n| run | observed prestige | moves after reset | moves after sync | mutation moves | researches | conservation errors | wall hits | wall median (min) |")
    print("|---|---:|---:|---:|---:|---:|---:|---:|---:|")
    for folder, rows in batches.items():
        if not folder.name.startswith("exchange-"):
            continue
        print("|", " | ".join(map(str, (folder.name, *(sum_field(rows, key) for key in (
              "exchange_transitions", "reset_moves", "sync_moves", "mutation_moves", "researches", "exchange_errors", "wall_reached")),
              middle(rows, "wall_active_minutes_median")))), "|")


if __name__ == "__main__":
    main()
