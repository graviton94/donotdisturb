#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../.."
out=${1:?Usage: run-spend.sh NEW_DIRECTORY}
mkdir "$out"
for var in ${!SIM_@}; do unset "$var"; done
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1 SIM_RULES=starMode=PathTen,commerceTrial=true
./gradlew -p tools/economy-sim installDist
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
"$sim" run-samples "$out/samples"
"$sim" run-compare "$out/samples" "$out/report"
python3 tools/economy-sim/run-spend-report.py "$out/report"
