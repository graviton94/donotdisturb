#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
out=${1:-/tmp/dnd-balance-smoke}
seeds=${SIM_SEEDS:-2}
access_seeds=${SIM_ACCESS_SEEDS:-5}
mkdir -p "$out"
out=$(cd "$out" && pwd)
if [[ ${SIM_SKIP_BUILD:-0} != 1 ]]; then
  ./gradlew -p tools/economy-sim installDist ${GRADLE_OFFLINE:-}
fi
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
export SIM_SCREEN_ONLY=1
"$sim" progression-audit "$out"
"$sim" long-growth "$out/normal" 90 "$seeds" all
for case in cheap roi payback; do
  case "$case" in
    cheap) sessions=2; minutes=10; reset=threshold ;;
    roi) sessions=4; minutes=15; reset=threshold ;;
    payback) sessions=6; minutes=20; reset=derivative ;;
  esac
  count=$seeds
  if [[ "$case" != roi ]]; then count=$access_seeds; fi
  SIM_PLAYER="$case" SIM_RESET_POLICY="$reset" "$sim" long-growth "$out/$case" 90 "$count" Free "$sessions" "$minutes"
done
SIM_RULES="${SIM_RULES:+$SIM_RULES,}manualIncomePermille=70000" "$sim" long-growth "$out/shock" 90 "$seeds" Free
for key in manualIncomePermille:7000 passiveYieldPermille:62 levelRatioPermille:2330; do
  name=${key%:*}
  base=${key#*:}
  step=$(((base + 50) / 100))
  SIM_RULES="${SIM_RULES:+$SIM_RULES,}$name=$((base + step))" "$sim" long-growth "$out/elastic-$name" 30 1 Free
done
python3 tools/economy-sim/progression-v3-summary.py "$out" balance_goals.json
if [[ ${SIM_RELEASE:-0} == 1 ]]; then
  "$sim" launch-v1 "$out/release" 84 8 all Best
  verdict=--release
  if [[ -n ${SIM_RULES:-} || ${SIM_LIVE_RULES:-0} == 1 ]]; then verdict=--variant; fi
  python3 tools/economy-sim/launch-v1-summary.py "$out/release/seeds.csv" "$verdict" | tee "$out/release/verdict.md"
fi

if [[ ${SIM_REQUIRE_INVARIANTS:-0} == 1 ]]; then
  python3 - "$out/summary.json" <<'PYTHON'
import json
import sys

with open(sys.argv[1]) as report:
    sys.exit(0 if all(json.load(report)["passes"].values()) else 1)
PYTHON
fi
