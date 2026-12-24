#!/usr/bin/env bash
# Growth scores by day on the growth rules, then the league tables and proposed thresholds. Run it again in a NEW
# directory whenever the economy changed; an unfinished one is continued. About an hour for 4 seeds and 84 days.
# GRADLE and JAVA_OPTS replace the build command and the simulator's memory and threads.
set -euo pipefail
cd "$(dirname "$0")/../.."
out=${1:?Usage: league-power.sh DIRECTORY [SEEDS] [DAYS]}
for var in ${!SIM_@}; do unset "$var"; done
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1 SIM_GROWTH_V1=1
${GRADLE:-./gradlew --offline} -p tools/economy-sim installDist
export JAVA_OPTS="${JAVA_OPTS:--Xmx1200m -XX:+UseSerialGC -Djava.util.concurrent.ForkJoinPool.common.parallelism=2}"
nice -n 15 tools/economy-sim/build/install/economy-sim/bin/economy-sim league-power "$out" "${2:-4}" "${3:-84}"
python3 tools/economy-sim/league_thresholds.py "$out/power.csv"
