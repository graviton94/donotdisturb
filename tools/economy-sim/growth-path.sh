#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/../.."
out=${1:?Usage: growth-path.sh NEW_OUTPUT_DIRECTORY}
mkdir "$out"
export SIM_SCREEN_ONLY=1 SIM_LIVE_RULES=1
unset SIM_RULES SIM_PATH_TARGET SIM_STAR_OWNER SIM_NO_MEGA SIM_LIVE_TUNING SIM_BOOK_CLAIMS SIM_AD_PLAN SIM_SPAM SIM_RESET_POLICY SIM_SYNC_AFTER_RESET SIM_DAILY_APP_EFFECTS SIM_JELLY_GUIDE_FOLLOW_PERCENT
./gradlew -p tools/economy-sim installDist
sim=tools/economy-sim/build/install/economy-sim/bin/economy-sim
"$sim" voucher-study "$out/fixed"
"$sim" voucher-study "$out/protect" protect
trial() {
    SIM_RULES="$2" "$sim" long-growth "$out/$1" 84 "$3" all 4 15 Best Synergy
}
trial run starMode=Path 8
trial ten starMode=Path,appDecadeJumpPermille=650 1
trial plus starMode=PathTen 8
SIM_PATH_TARGET=game_monster trial target starMode=PathTen 2
python3 tools/economy-sim/growth-path-report.py "$out" "$out/report"
