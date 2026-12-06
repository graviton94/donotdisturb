"""Compare Data pack ladders and archive purchase costs without changing game rules."""
import csv
import heapq
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TARGETS = {"card": 90, "miru_skin": 480, "archive_set": 1200, "set_after_monthly_parts": 980, "tier10_star3": 1020}


def minimum_purchase(need, prices, amounts, first_available):
    """Exact lowest cost with repeat packs and at most one double grant."""
    queue = [(0, 0, 0, first_available, ())]
    best = {(0, first_available): (0, 0)}
    while queue:
        cost, count, owned, first, path = heapq.heappop(queue)
        if owned >= need:
            return cost, path
        if best.get((owned, first)) != (cost, count):
            continue
        for price, amount in zip(prices, amounts):
            grant = amount * (2 if first else 1)
            key = (min(need, owned + grant), False)
            score = (cost + price, count + 1)
            if key not in best or score < best[key]:
                best[key] = score
                heapq.heappush(queue, (*score, *key, (*path, (price, grant))))
    raise ValueError(f"No purchasable Data pack for {need}")


def main():
    catalog = json.loads((ROOT / "tools/play/products.json").read_text())
    packs = [item for item in catalog["inapp"] if item["id"].startswith("data_")]
    prices = [item["krw"] for item in packs]
    current = [int(item["id"].split("_")[1]) for item in packs]
    assert prices == [2200, 5900, 12000, 33000, 69000, 119000]
    ladders = {
        "current": current,
        "moderate": [100, 450, 1000, 2900, 6400, 11800],
        "strong": [100, 360, 800, 2400, 5200, 9600],
    }
    columns = ("ladder", "goal", "goal_data", "balance", "first_topup_available", "additional_krw",
               "received_data", "purchases")
    rows = []
    for name, amounts in ladders.items():
        for target, data in TARGETS.items():
            for balance in (0, 120, 480):
                for first in (False, True):
                    cost, path = minimum_purchase(max(0, data - balance), prices, amounts, first)
                    rows.append((name, target, data, balance, int(first), cost, sum(grant for _, grant in path),
                                 "+".join(str(price) for price, _ in path)))
    out = ROOT / "docs/balance/data-purchase-floors.csv"
    with out.open("w", newline="") as handle:
        writer = csv.writer(handle, lineterminator="\n")
        writer.writerow(columns)
        writer.writerows(rows)


if __name__ == "__main__":
    main()
