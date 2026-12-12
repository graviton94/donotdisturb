#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../.."
out=${1:?Usage: star-study.sh NEW_DIRECTORY}
mkdir "$out"
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1
unset SIM_RULES SIM_STAR_OWNER SIM_NO_MEGA SIM_LIVE_TUNING SIM_BOOK_CLAIMS SIM_AD_PLAN SIM_SPAM SIM_RESET_POLICY SIM_SYNC_AFTER_RESET SIM_DAILY_APP_EFFECTS SIM_JELLY_GUIDE_FOLLOW_PERCENT
./gradlew -p tools/economy-sim installDist
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
"$sim" star-study "$out/study"
run() {
    "$sim" long-growth "$out/$1" 84 8 all 4 15 Best Synergy
}
run base
SIM_RULES=starMode=Evolved run Evolved
SIM_RULES=starMode=Sets run Sets
SIM_RULES=starMode=Sets SIM_NO_MEGA=1 run NoMega
SIM_RULES=starMode=RankSets run RankSets
SIM_RULES=starMode=Sets SIM_STAR_OWNER=Focus run Focus
SIM_RULES=starMode=Sets SIM_STAR_OWNER=Spread run Spread
python3 tools/economy-sim/star_report.py "$out" "$out/report"
