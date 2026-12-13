#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
out=${1:?Usage: growth-v1.sh NEW_DIRECTORY}
mkdir "$out"
for var in ${!SIM_@}; do unset "$var"; done
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1
./gradlew --offline -p tools/economy-sim installDist
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
export JAVA_OPTS="-Xmx3g -XX:ActiveProcessorCount=4"
for n in 0 6 12 24; do "$sim" voucher-study "$out/charge/$n" "$n"; done
SIM_PHONE_GUARD=0 SIM_DEEP_STEPS=0 SIM_GROWTH_V1=1 "$sim" long-growth "$out/long" 84 8 all 4 15 Best Synergy
python3 tools/economy-sim/growth-v1-report.py "$out/long" "$out/charge" "$out/report"
