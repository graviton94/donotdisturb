#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
out=${1:?Usage: second-deck.sh NEW_DIRECTORY}
mkdir "$out"
for name in ${!SIM_@}; do unset "$name"; done
export SIM_GROWTH_V1=1 SIM_LIVE_RULES=1 SIM_SCREEN_ONLY=1
export JAVA_OPTS="-Xmx3g -XX:ActiveProcessorCount=4"
./gradlew --offline -p tools/economy-sim installDist
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
"$sim" mastery "$out/replay" 168 1 "$out/states"
"$sim" second-deck "$out/states" "$out/windows.csv"
mkdir "$out/report"
"$sim" collection-cost "$out/states" "$out/report/collection.csv"
"$sim" second-sources "$out/states" "$out/report/sources.csv"
python3 tools/economy-sim/second-deck.py "$out/replay" "$out/windows.csv" "$out/report"
