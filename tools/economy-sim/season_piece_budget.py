"""Replay 28-day cosmetic budgets from the committed core economy ledger."""

import csv
import gzip
import statistics
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
BALANCE = ROOT / "docs/balance"
PART_PRICES = (12, 12, 18, 22)
SET_PRICE = sum(PART_PRICES)
WEEKLY_PIECES = {"participant": 1, "top100": 3, "top10": 5, "first": 8}
CANDIDATE_WEEKLY_PIECES = {**WEEKLY_PIECES, "top10": 14, "first": 16}
ARCHIVE_PRICES = {"sd": 96, "full": 144, "pair": 216}


def replay_rows():
    ledger = defaultdict(dict)
    with gzip.open(BALANCE / "season-cosmetics-data/pieces-by-day.csv.gz", "rt") as source:
        for row in csv.DictReader(source):
            ledger[row["profile"], int(row["seed"])][int(row["day"])] = row

    for (profile, seed), days in sorted(ledger.items()):
        for period, first_day in enumerate(range(1, 113, 28), start=1):
            before, after = days.get(first_day - 1, {}), days[first_day + 27]
            baseline = int(after["total"]) - int(before.get("total", 0))
            weekly_claims = (int(after["weekly"]) - int(before.get("weekly", 0))) // WEEKLY_PIECES["participant"]
            outside_weekly_settlement = baseline - weekly_claims * WEEKLY_PIECES["participant"]
            for policy, payouts in (("current", WEEKLY_PIECES), ("candidate", CANDIDATE_WEEKLY_PIECES)):
                for tier, payout in payouts.items():
                    earned = outside_weekly_settlement + weekly_claims * payout
                    yield {
                        "policy": policy, "profile": profile, "seed": seed, "period": period, "tier": tier,
                        "weekly_claims": weekly_claims, "outside_weekly_settlement": outside_weekly_settlement,
                        "earned": earned, "set_price": SET_PRICE, "can_buy_set": int(earned >= SET_PRICE),
                        "balance_if_buying_set": earned - SET_PRICE,
                    }


def main():
    rows = list(replay_rows())
    with (BALANCE / "season-piece-budget.csv").open("w", newline="") as target:
        writer = csv.DictWriter(target, fieldnames=rows[0].keys(), lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)

    print(f"monthly set: {SET_PRICE}; archive: {ARCHIVE_PRICES}")
    for policy, payouts in (("current", WEEKLY_PIECES), ("candidate", CANDIDATE_WEEKLY_PIECES)):
        for tier in payouts:
            cohort = [row for row in rows if row["policy"] == policy and row["tier"] == tier and row["period"] > 1]
            earned = [row["earned"] for row in cohort]
            filled = sum(row["can_buy_set"] for row in cohort)
            print(policy, tier, f"{filled}/{len(cohort)}", min(earned), statistics.median(earned), max(earned))


if __name__ == "__main__":
    main()
