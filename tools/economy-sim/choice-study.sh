#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../.."
out=${1:?Usage: choice-study.sh NEW_DIRECTORY}
mkdir "$out"
for var in ${!SIM_@}; do unset "$var"; done
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1 SIM_RULES=starMode=PathTen,commerceTrial=true,runSpamTreatment=Combo
./gradlew -p tools/economy-sim installDist
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
export JAVA_OPTS="-Xmx4g -XX:ActiveProcessorCount=4"
"$sim" choice-study "$out" 84 8 auto
"$sim" choice-study "$out" 84 1 preset
"$sim" choice-study "$out" 84 1 focus
python3 tools/economy-sim/choice-report.py "$out"
