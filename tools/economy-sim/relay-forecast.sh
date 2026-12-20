#!/usr/bin/env bash
# Arguments: the historical second-deck states folder, and a fresh output directory.
set -euo pipefail
states=$(realpath "${1:?missing states}")
out=$(realpath -m "${2:?missing output directory}")
mkdir "$out"
cd "$(dirname "$0")/../.."
base=tools/economy-sim
./gradlew --offline -p "$base" installDist
export JAVA_OPTS="-Xmx2g -XX:ActiveProcessorCount=4"
"$base/build/install/economy-sim/bin/economy-sim" relay-forecast "$states" "$out/choices.csv"
java -Xmx2g -XX:ActiveProcessorCount=4 -cp "$base/build/install/economy-sim/lib/*" "$base/RelayDeckWindow.java" "$states" >"$out/unsorted"
{
    echo 'profile,day,deck,width,reach,moves,tries,won,steps,fever,directP,walletP'
    LC_ALL=C sort "$out/unsorted"
} >"$out/windows.csv"
python3 "$base/relay_forecast_report.py" "$out/choices.csv" "$out/windows.csv"
java -Dtrace=true -Xmx2g -XX:ActiveProcessorCount=4 -cp "$base/build/install/economy-sim/lib/*" "$base/RelayDeckWindow.java" "$states" >"$out/trace-totals" 2>"$out/trace"
python3 "$base/relay_peaks.py" "$out/trace" >"$out/peaks.csv"
