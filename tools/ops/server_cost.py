#!/usr/bin/env python3
"""What the server costs a month: docs/platform/server-design.md 7장. Change a number under PLAYERS and run it again.

The operations of one call are counted in the code (functions/main.py, platform/Account.kt); how people play is a guess until
the closed test measures it. Prices: cloud.google.com/firestore/pricing, /run/pricing and the Remote Config pricing page, 2026-12-24,
one US region (us-central1), in dollars; nam5 costs more and Seoul has its own price. usage: python3 tools/ops/server_cost.py"""

# guesses per daily player
PLAYERS = dict(
    signed_in=0.5,        # share that is signed in
    sessions=4,           # app opens a day
    minutes=10,           # length of one
    fetches_after=2.5,    # Remote Config fetches a day at one per six hours
    ranked=0.2,           # share that plays ranked (daily challenge or contest)
    runs=2,               # runs a day of those
    boards=0.6,           # board openings a day, over all players
    login_warm=1.0,       # wake-up calls to login a day, over all players
    # seconds of a server a call keeps busy, at one processor
    begin_s=0.2, submit_s=1.5, warm_s=0.1, verify_s=0.5,
    save_kb=3, board_kb=0.3,
    # friends (10장): share that opens the screen a day, friends a gift goes to, calls (look, take, send), seconds a call
    friendly=0.3, gifts=4, friend_calls=3, friend_s=0.15,
)
READ, WRITE, STORE = 0.03 / 100_000, 0.09 / 100_000, 0.15
CPU, MEMORY, REQUEST = 0.000024, 0.0000025, 0.40 / 1_000_000
FETCH, EGRESS = 0.000006, 0.12
FREE_DAY = dict(reads=50_000, writes=20_000, fetches=100_000)
FREE_MONTH = dict(cpu=180_000, memory=360_000, requests=2_000_000, egress=10, storage=1)


def day(stage):
    """Per daily player and day. stage 0: before this work, 1: with it, 2: with one summary document per league, 3: and friends."""
    p = PLAYERS
    runs = p["ranked"] * p["runs"]
    saves = p["sessions"] * (p["minutes"] // 3 + 1 if stage == 0 else p["minutes"] // 15 + 1)
    board = 26 if stage < 2 else 3
    social = p["friendly"] if stage > 2 else 0
    return dict(
        writes=social * (2 + p["gifts"]) + p["signed_in"] * saves + runs * (5 if stage == 0 else 6 if stage == 1 else 7) + p["ranked"] * 2 / 7,
        reads=social * (p["friend_calls"] + p["gifts"]) + p["boards"] * board + runs * (6 if stage == 0 else 7 if stage == 1 else 8) + p["ranked"] * 2 * 2 / 7,
        fetches=p["sessions"] if stage == 0 else p["fetches_after"],
        requests=social * p["friend_calls"] + runs * 3 + p["login_warm"],
        cpu=social * p["friend_calls"] * p["friend_s"] + runs * (p["begin_s"] + p["submit_s"] + p["verify_s"]) + p["login_warm"] * p["warm_s"],
        egress=p["boards"] * board * p["board_kb"] / 1024 / 1024,
    )


def month(players, stage):
    use = {k: v * players for k, v in day(stage).items()}
    paid = {k: max(0, use[k] - FREE_DAY[k]) * 30 for k in FREE_DAY}
    over = lambda k, amount: max(0, amount - FREE_MONTH[k])
    firestore = paid["reads"] * READ + paid["writes"] * WRITE + over("storage", players * 5 * PLAYERS["save_kb"] / 1024 / 1024) * STORE \
        + over("egress", use["egress"] * 30) * EGRESS
    compute = over("cpu", use["cpu"] * 30) * CPU + over("memory", use["cpu"] * 30 * 0.5) * MEMORY + over("requests", use["requests"] * 30) * REQUEST
    return firestore, compute, paid["fetches"] * FETCH, use


if __name__ == "__main__":
    for stage, name in enumerate(("before", "now", "with summary documents", "with friends")):
        for players in (1_000, 10_000, 100_000):
            f, c, r, use = month(players, stage)
            print(f"{name:23} {players:7,}  reads {use['reads']:11,.0f}/day  writes {use['writes']:9,.0f}/day  calls {use['requests']:8,.0f}/day  busy {use['cpu']:8,.0f}s/day"
                  f"   Firestore ${f:6.2f}  compute ${c:6.2f}  Remote Config ${r:6.2f}  = ${f + c + r:7.2f}/month")
