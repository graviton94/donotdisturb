#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../.."
out=${1:?Usage: commerce-trial.sh NEW_DIRECTORY}
mkdir "$out"
unset SIM_PATH_TARGET SIM_STAR_OWNER SIM_NO_MEGA SIM_LIVE_TUNING SIM_BOOK_CLAIMS SIM_AD_PLAN SIM_SPAM SIM_RESET_POLICY SIM_SYNC_AFTER_RESET SIM_DAILY_APP_EFFECTS SIM_JELLY_GUIDE_FOLLOW_PERCENT
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1 SIM_RULES=starMode=PathTen,commerceTrial=true
./gradlew -p tools/economy-sim installDist
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
"$sim" commerce-catalog "$out/report"
SIM_RULES="$SIM_RULES,retainOverclock=false" "$sim" long-growth "$out/raw" 84 8 all 4 15 Best Synergy
"$sim" long-growth "$out/plus" 84 8 Pass,Spend30,Spend100 4 15 Best Synergy
SIM_PATH_TARGET=game_monster "$sim" long-growth "$out/focus" 84 2 Pass,Spend30,Spend100 4 15 Best Synergy
python3 tools/economy-sim/commerce-report.py "$out/raw" "$out/report" "$out/plus" "$out/focus"
