#!/usr/bin/env bash
# Growth scores by day on the growth rules, then the league tables and proposed thresholds.
# An unfinished DIRECTORY is continued: finished accounts are not played again.
set -euo pipefail
cd "$(dirname "$0")/../.."
out=${1:?Usage: league-power.sh DIRECTORY [SEEDS] [DAYS]}
for var in ${!SIM_@}; do unset "$var"; done
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1 SIM_GROWTH_V1=1
./gradlew --offline -p tools/economy-sim installDist
export JAVA_OPTS="${JAVA_OPTS:--Xmx2g}"
tools/economy-sim/build/install/economy-sim/bin/economy-sim league-power "$out" "${2:-4}" "${3:-84}"
python3 tools/economy-sim/league_thresholds.py "$out/power.csv"
