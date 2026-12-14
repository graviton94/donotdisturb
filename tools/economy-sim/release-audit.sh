#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
out=${1:?Usage: release-audit.sh NEW_DIRECTORY}
mkdir "$out"
for name in ${!SIM_@}; do unset "$name"; done
export SIM_GROWTH_V1=1 SIM_LIVE_RULES=1 SIM_SCREEN_ONLY=1
export JAVA_OPTS="-Xmx3g -XX:ActiveProcessorCount=4"
./gradlew --offline -p core test
./gradlew --offline -p tools/economy-sim installDist
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
"$sim" long-growth "$out/base" 84 8 all 4 15 Best Synergy
"$sim" integrated "$out/focus" 168 1
"$sim" mastery "$out/mastery" 168 1
python3 tools/economy-sim/release-audit.py "$out/base" "$out/focus" "$out/mastery" "$out/report"
