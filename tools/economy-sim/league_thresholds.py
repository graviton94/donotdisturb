"""League thresholds from power.csv (league-power.sh): what the ones in the game do, and the fewest that spread well.

A good spread, checked on every simulated account (each player type counts the same):
  1. a new player leaves the first league on day 1 or 2;
  2. a free player reaches a new league at least every 14 days until the last day;
  3. no league holds more than about 35% of the players.
Few leagues are better than many: a league needs people in it. So each league is made as wide as the rules allow,
and as a rule not narrower than a tenfold of growth (1,000 points). That floor is why days 1 and 3 stay crowded: everyone
starts alike. A real week mixes players of every age, so the fullest league of such a week is printed as well, with
as many of each age as still come back by the project's goals (30% the next day, 8% after a week).
"""
import csv
import math
import re
import sys
from collections import defaultdict
from pathlib import Path
from statistics import median

DAYS = (1, 3, 7, 14, 28, 56, 84)
MOST = 0.35      # share of accounts in one league, up to 40% counts as "about"
WAIT = 14        # days a free player may stay in one league
GRID = 500       # thresholds are round numbers
LEAST = 1_000    # and a league spans at least ten times the growth
NAMED = 7        # leagues with a name; the ones above repeat every STEP points
RULES = Path(__file__).parents[2] / "core/src/main/kotlin/com/graviton94/notificationcleaner/core/Ranked.kt"


def load(file):
    accounts = defaultdict(dict)
    with open(file, encoding="utf-8") as f:
        for row in csv.DictReader(f):
            accounts[row["profile"], int(row["seed"])][int(row["day"])] = int(row["power"])
    last = {max(days) for days in accounts.values()}
    if len(last) != 1 or any(len(days) != max(days) for days in accounts.values()):
        raise SystemExit("Every account must be played to the same day")
    order = ("Free", "Ads", "Pass", "Spend30", "Spend100")
    return dict(sorted(accounts.items(), key=lambda a: (order.index(a[0][0]), a[0][1]))), last.pop()


def current():
    text = RULES.read_text(encoding="utf-8")
    opens = re.search(r"val opens = listOf\(([^)]*)\)", text)[1]
    return [int(x.replace("_", "")) for x in opens.split(",")], int(re.search(r"const val STEP = ([\d_]+)", text)[1].replace("_", ""))


def edge(opens, step, league):
    return opens[league] if league < len(opens) else opens[-1] + (league - len(opens) + 1) * step


def league(opens, step, power):
    n = 0
    while power >= edge(opens, step, n + 1):
        n += 1
    return n


def share(accounts, day, low, high):
    return sum(low <= days[day] < high for days in accounts.values()) / len(accounts)


def back(day):
    """Players still there on their [day]th day, of one install day: through 30% on day 2 and 8% on day 8."""
    return 1.0 if day == 1 else 0.30 * (day - 1) ** (math.log(0.08 / 0.30) / math.log(7))


def mix(accounts, last, low, high):
    """Share of all players, whatever their age, whose growth score lies in the league."""
    ages = {day: back(day) for day in range(1, last + 1)}
    return sum(w * share(accounts, day, low, high) for day, w in ages.items()) / sum(ages.values())


def longest_stay(days, last, low, high):
    """Days between reaching [low] and reaching [high], or the last day played."""
    first = next((d for d in range(1, last + 1) if days[d] >= low), None)
    if first is None:
        return 0
    return next((d for d in range(first, last + 1) if days[d] >= high), last) - first


def fits(accounts, last, low, high):
    """Does one league from [low] to [high] keep rules 2 and 3?"""
    return (all(share(accounts, day, low, high) <= MOST + 1e-9 for day in DAYS if day <= last) and
            all(longest_stay(days, last, low, high) <= WAIT for (payer, _), days in accounts.items() if payer == "Free"))


def propose(accounts, last):
    top = max(days[last] for days in accounts.values())
    opens = [0, min(days[min(2, last)] for days in accounts.values()) // GRID * GRID]   # rule 1
    while len(opens) < NAMED:
        width = LEAST
        while opens[-1] + width < top and fits(accounts, last, opens[-1], opens[-1] + width + GRID):
            width += GRID
        opens.append(opens[-1] + width)
    step = LEAST
    for wider in range(LEAST, max(LEAST, top - opens[-1]) + GRID, GRID):
        if all(fits(accounts, last, low, low + wider) for low in range(opens[-1], top + 1, wider)):
            step = wider
    # Growth slows down at the end: narrow the repeating leagues until nobody free waits too long in one.
    while step > GRID and any(longest_stay(days, last, low, low + step) > WAIT for (payer, _), days in accounts.items()
                              if payer == "Free" for low in range(opens[-1], top + 1, step)):
        step -= 100
    return opens, step


def show(title, accounts, last, opens, step):
    print(f"\n## {title}: {', '.join(f'{x:,}' for x in opens)}, then every {step:,}")
    payers = list(dict.fromkeys(payer for payer, _ in accounts))
    highest = max(league(opens, step, days[last]) for days in accounts.values())

    print("\nDay each league opens (median of the seeds, - = not reached by all)")
    print("league".ljust(8) + "from".rjust(8) + "".join(p.rjust(10) for p in payers))
    for n in range(1, highest + 1):
        low, cells = edge(opens, step, n), []
        for payer in payers:
            days = [next((d for d in range(1, last + 1) if a[d] >= low), None) for (p, _), a in accounts.items() if p == payer]
            cells.append("-" if None in days else f"{median(days):g}")
        print(str(n).ljust(8) + f"{low:,}".rjust(8) + "".join(c.rjust(10) for c in cells))

    shown = [d for d in DAYS if d <= last]
    print("\nShare of accounts per league, and how many of " + "/".join(payers))
    print("league".ljust(8) + "".join(f"day {d}".rjust(18) for d in shown))
    for n in range(highest + 1):
        cells = []
        for day in shown:
            here = [p for (p, _), a in accounts.items() if league(opens, step, a[day]) == n]
            cells.append(f"{len(here) / len(accounts):.0%} {'/'.join(str(here.count(p)) for p in payers)}" if here else "")
        if any(cells):
            print(str(n).ljust(8) + "".join(c.rjust(18) for c in cells))

    left = [next((d for d in range(1, last + 1) if league(opens, step, a[d]) > 0), last + 1) for a in accounts.values()]
    stays = {}
    for (payer, seed), a in accounts.items():
        if payer == "Free":
            stays[seed] = max((longest_stay(a, last, edge(opens, step, n), edge(opens, step, n + 1)), n)
                              for n in range(league(opens, step, a[last]) + 1))
    alike = {d: max(sum(league(opens, step, a[d]) == n for a in accounts.values()) for n in range(highest + 1)) / len(accounts) for d in shown}
    print(f"\n1. out of the first league by day {max(left)} (needs 2): {'ok' if max(left) <= 2 else 'NO'}")
    if stays:
        days, where = max(stays.values())
        print(f"2. longest a free player stays in one league: {days} days, in league {where} (needs {WAIT}): {'ok' if days <= WAIT else 'NO'}")
    full, where = max((mix(accounts, last, edge(opens, step, n), edge(opens, step, n + 1)), n) for n in range(highest + 1))
    over = [str(d) for d, x in alike.items() if x > MOST + 0.05 + 1e-9]
    print("3. fullest league: " + ", ".join(f"day {d} {x:.0%}" for d, x in alike.items()) + f" (needs about {MOST:.0%}): " +
          (f"NO on day {', '.join(over)}" if over else "ok"))
    print(f"   in a week of players of every age: {full:.0%}, league {where}")


if __name__ == "__main__":
    accounts, last = load(sys.argv[1])
    print(f"{len(accounts)} accounts, {last} days")
    show("In the game", accounts, last, *current())
    show("Proposed", accounts, last, *propose(accounts, last))
