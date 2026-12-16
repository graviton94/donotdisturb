"""Sound effects written as MIDI (recipes: docs/design/sfx-midi-refs.md) -> docs/design/sfx/<name>.mid.
Render previews with a General MIDI soundfont, e.g.
  fluidsynth -ni -F out.wav -r 44100 /usr/share/sounds/sf2/FluidR3_GM.sf2 docs/design/sfx/pop-1.mid
python3 tools/game-page/sfx_mid.py"""
import pathlib
import mido

OUT = pathlib.Path(__file__).parent.parent.parent / "docs" / "design" / "sfx"
TPQ, BPM = 480, 120
SEC = TPQ * BPM // 60  # ticks per second
NOTE = {"C": 0, "C#": 1, "D": 2, "D#": 3, "E": 4, "F": 5, "F#": 6, "G": 7, "G#": 8, "A": 9, "A#": 10, "B": 11}
# General MIDI programs (0-based) and drum keys (channel 10)
MARIMBA, CELESTA, GLOCK, MUSICBOX, VIBES, TRUMPET, BRASS, TIMPANI, PIZZ = 12, 8, 9, 10, 11, 56, 61, 47, 45
KICK, CLAVES, WOOD_HI, HAT, CRASH, SPLASH, TRI_OPEN, CHIME = 36, 75, 76, 42, 49, 55, 81, 84


def m(name):
    return 12 * (int(name[-1]) + 1) + NOTE[name[:-1]]


class Sfx:
    def __init__(self):
        self.ev, self.progs = [], {}

    def prog(self, ch, p):
        self.progs[ch] = p
        return self

    def note(self, ch, n, t, dur, vel):
        n = m(n) if isinstance(n, str) else n
        self.ev += [(round(t * SEC), 1, ch, n, vel), (round((t + dur) * SEC), 0, ch, n, 0)]
        return self

    def drum(self, key, t, vel, dur=0.05):
        return self.note(9, key, t, dur, vel)

    def save(self, name, tail=0.6, out=None):
        mid = mido.MidiFile(ticks_per_beat=TPQ)
        tr = mido.MidiTrack()
        mid.tracks.append(tr)
        tr.append(mido.MetaMessage("set_tempo", tempo=mido.bpm2tempo(BPM)))
        tr.append(mido.MetaMessage("track_name", name=name))
        for ch, p in self.progs.items():
            tr.append(mido.Message("program_change", channel=ch, program=p))
            tr.append(mido.Message("control_change", channel=ch, control=91, value=28))  # a little room
        last = 0
        end = max(e[0] for e in self.ev) + round(tail * SEC)
        for tick, on, ch, n, vel in sorted(self.ev, key=lambda e: (e[0], e[1])):
            tr.append(mido.Message("note_on" if on else "note_off", channel=ch, note=n, velocity=vel, time=tick - last))
            last = tick
        tr.append(mido.MetaMessage("end_of_track", time=end - last))
        out = pathlib.Path(out) if out else OUT
        out.mkdir(parents=True, exist_ok=True)
        mid.save(out / f"{name}.mid")


# Close to Kenney's pluck_001: about 0.1 s, fundamental near A4 (440 Hz), quick decay, no bright top.
PENTA = ["A4", "C5", "D5", "E5", "G5", "A5", "C6", "D6", "E6", "G6", "A6", "C7"]
KALIMBA, NYLON = 108, 24
POP_VOICES = {"a": (KALIMBA, PIZZ), "b": (NYLON, PIZZ)}  # (lead, body) per variant


def _pop_note(s, n, t, vel):
    s.note(0, n, t, 0.07, vel).note(1, m(n) - 12, t, 0.05, int(vel * 0.45))


def pop(combo, v="a"):
    """Chain pop: a short soft pluck, one pentatonic step higher per combo."""
    lead, body = POP_VOICES[v]
    s = Sfx().prog(0, lead).prog(1, body)
    _pop_note(s, PENTA[min(combo, len(PENTA)) - 1], 0, 82 + combo * 3)
    s.save(f"pop-{v}-{combo}", tail=0.25)


def pop_run(v="a"):
    """The seven pop steps in a row, as heard in one long chain."""
    lead, body = POP_VOICES[v]
    s = Sfx().prog(0, lead).prog(1, body)
    for i, n in enumerate(PENTA):
        _pop_note(s, n, i * 0.13, 82 + i * 3)
    s.save(f"pop-{v}-run", tail=0.3)


def coin(steps=12):
    """Score roll-up ticks: glockenspiel from A6 up a whole tone each step, a soft closed hat under each,
    the last step an octave up with a short C major chord."""
    s = Sfx().prog(0, GLOCK).prog(1, MUSICBOX).prog(2, VIBES)
    base = m("A5")
    for i in range(steps):
        t = i * 0.055
        n = base + (2 * i) % 24  # wraps after an octave so it never runs out of range
        s.note(0, n, t, 0.06, 70 + i * 3).drum(HAT, t, 30, 0.02)
    t = steps * 0.055 + 0.03
    s.note(0, base + 24, t, 0.4, 112).note(1, "C7", t, 0.4, 70)
    for n in ("C5", "E5", "G5"):
        s.note(2, n, t, 0.45, 64)
    s.save("coin-roll", tail=0.9)


def coin_one():
    """A single coin tick for small gains."""
    s = Sfx().prog(0, GLOCK).prog(1, MUSICBOX)
    s.note(0, "B6", 0, 0.05, 92).note(1, "E7", 0.045, 0.18, 82).drum(HAT, 0, 26, 0.02)
    s.save("coin-tick", tail=0.4)


def levelup():
    """Level-up: brass pickup G4 C5 E5 (8ths) into a long G5, a timpani roll crescendo under it,
    crash at the medal hit and one celesta sparkle at the end."""
    s = Sfx().prog(0, BRASS).prog(1, TRUMPET).prog(2, TIMPANI).prog(3, CELESTA).prog(4, GLOCK)
    e = 0.25  # an 8th at 120 bpm
    for k in range(10):  # roll: 1 beat, getting louder
        s.note(2, "G2", k * 0.05, 0.05, 40 + k * 7)
    for i, n in enumerate(("G4", "C5", "E5")):
        s.note(0, n, i * e * 0.6, e * 0.55, 92).note(1, n, i * e * 0.6, e * 0.5, 80)
    hit = 3 * e * 0.6
    for n in ("C5", "E5", "G5"):
        s.note(0, n, hit, 1.0, 104)
    s.note(1, "G5", hit, 1.0, 110).note(1, "C6", hit + 0.02, 0.9, 70)
    s.note(2, "C2", hit, 0.6, 118).drum(CRASH, hit, 96, 0.8).drum(KICK, hit, 110)
    s.note(4, "G6", hit + 0.02, 0.4, 80).note(4, "C7", hit + 0.1, 0.4, 76)
    s.note(3, "C7", hit + 0.9, 0.4, 88).note(3, "G7", hit + 0.98, 0.4, 60)
    s.save("levelup", tail=1.2)


def record():
    """New record: bell arpeggio C5..C7 in 16ths, coins pouring in 32nds under it,
    then a C major chord held about 1.5 s."""
    s = Sfx().prog(0, GLOCK).prog(1, CELESTA).prog(2, VIBES).prog(3, BRASS).prog(4, MUSICBOX)
    arp = ["C5", "E5", "G5", "C6", "E6", "G6", "C7"]
    st = 0.125  # 16th at 120 bpm
    for i, n in enumerate(arp):
        s.note(0, n, i * st, 0.2, 84 + i * 5).note(1, n, i * st, 0.15, 60)
    for k in range(int(len(arp) * 2)):  # 32nd-note coin pour, rising
        s.note(4, m("E6") + (k * 2) % 14, k * st / 2, 0.04, 40 + k * 2).drum(HAT, k * st / 2, 22, 0.02)
    hold = len(arp) * st
    for n in ("C4", "G4", "C5", "E5", "G5"):
        s.note(3, n, hold, 1.5, 84)
    for n in ("C6", "E6", "G6", "C7"):
        s.note(2, n, hold, 1.5, 70)
    s.note(0, "C7", hold, 0.8, 110).drum(CRASH, hold, 70, 1.2).drum(TRI_OPEN, hold + 0.05, 60, 0.8)
    for k, n in enumerate(("G6", "C7", "E7")):  # last coins land on top
        s.note(4, n, hold + 0.35 + k * 0.12, 0.2, 70)
    s.save("record", tail=1.6)


if __name__ == "__main__":
    for old in OUT.glob("pop-*.mid"):
        old.unlink()
    for v in POP_VOICES:
        for c in range(1, 8):
            pop(c, v)
        pop_run(v)
    coin_one()
    coin()
    levelup()
    record()
    print("\n".join(sorted(p.name for p in OUT.glob("*.mid"))))
