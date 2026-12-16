#!/bin/bash
# render.sh in.mid out.mp3 : GM render, trim only the trailing silence, peak to -3 dB
set -e; w=$(mktemp --suffix .wav); t=$(mktemp --suffix .wav)
fluidsynth -ni -q -g 0.8 -F $w -r 44100 /usr/share/sounds/sf2/FluidR3_GM.sf2 "$1" >/dev/null 2>&1
ffmpeg -loglevel error -y -i $w -af "areverse,silenceremove=start_periods=1:start_threshold=-55dB,areverse,afade=t=out:st=0:d=0" $t
pk=$(ffmpeg -i $t -af volumedetect -f null - 2>&1 | sed -n 's/.*max_volume: \(-*[0-9.]*\) dB/\1/p')
g=$(python3 -c "print(-3-($pk))")
ffmpeg -loglevel error -y -i $t -af "volume=${g}dB" -c:a libmp3lame -q:a 3 "$2"; rm -f $w $t
