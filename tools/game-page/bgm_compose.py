"""Background music, composed as MIDI and rendered with a General MIDI soundfont into seamless ogg loops.
  python3 tools/game-page/bgm_compose.py OUT_DIR   (needs fluidsynth + FluidR3_GM.sf2, ffmpeg, mido, numpy)
Writes OUT_DIR/<name>.mid and <name>.ogg for title, main and fever; the game copies the ogg files to tools/game-page/bgm/.
Each loop is rendered twice in a row and the second pass is kept, so the reverb tail of the end runs into the start."""
import pathlib, subprocess, sys
import mido
import numpy as np

SF2 = "/usr/share/sounds/sf2/FluidR3_GM.sf2"
SR = 44100
TPQ = 480
NOTE = {"C": 0, "C#": 1, "Db": 1, "D": 2, "D#": 3, "Eb": 3, "E": 4, "F": 5, "F#": 6, "Gb": 6, "G": 7, "G#": 8, "Ab": 8, "A": 9, "A#": 10, "Bb": 10, "B": 11}
CHORDS = {"": (0, 4, 7), "m": (0, 3, 7), "7": (0, 4, 7, 10), "maj7": (0, 4, 7, 11), "m7": (0, 3, 7, 10), "sus4": (0, 5, 7), "add9": (0, 4, 7, 14), "sus2": (0, 2, 7)}
# General MIDI programs (0-based)
EP, MUSICBOX, VIBES, MARIMBA, GLOCK, CELESTA, KALIMBA = 4, 10, 11, 12, 9, 8, 108
NYLON, HARP, STRINGS, SLOW_STR, PIZZ, FLUTE, PICCOLO = 24, 46, 48, 49, 45, 73, 72
FBASS, SYNBASS, BRASS, SYNBRASS, SQUARE_LEAD, WARM_PAD, ACC_BASS = 33, 38, 61, 62, 80, 89, 32
KICK, STICK, SNARE, CLAP, HAT, OHAT, PEDAL, CRASH, RIDE, SHAKER, TAMB, TRI, WOOD = 36, 37, 38, 39, 42, 46, 44, 49, 51, 70, 54, 81, 76


def m(name):
    return 12 * (int(name[-1]) + 1) + NOTE[name[:-1]]


def chord(name):
    """'F', 'Am', 'Gm7', 'C/E' -> (root pitch class, intervals, bass pitch class)"""
    name, _, slash = name.partition("/")
    root = name[:2] if len(name) > 1 and name[1] in "#b" else name[:1]
    return NOTE[root], CHORDS[name[len(root):]], NOTE[slash] if slash else NOTE[root]


class Song:
    def __init__(self, bpm):
        self.bpm, self.ev, self.progs, self.vol = bpm, [], {}, {}

    def ch(self, ch, prog, vol=100, rev=40, cho=0):
        self.progs[ch], self.vol[ch] = prog, (vol, rev, cho)

    def note(self, ch, n, beat, dur, vel):
        n = m(n) if isinstance(n, str) else n
        self.ev += [(round(beat * TPQ), 1, ch, n, max(1, min(127, int(vel)))), (round((beat + dur) * TPQ), 0, ch, n, 0)]

    def drum(self, key, beat, vel, dur=0.1):
        self.note(9, key, beat, dur, vel)

    def save(self, path, loops=2):
        """Write the song `loops` times back to back (the renderer keeps the second pass)."""
        mid = mido.MidiFile(ticks_per_beat=TPQ)
        tr = mido.MidiTrack()
        mid.tracks.append(tr)
        tr.append(mido.MetaMessage("set_tempo", tempo=mido.bpm2tempo(self.bpm)))
        for c, p in self.progs.items():
            v, r, h = self.vol[c]
            tr += [mido.Message("program_change", channel=c, program=p), mido.Message("control_change", channel=c, control=7, value=v),
                   mido.Message("control_change", channel=c, control=91, value=r), mido.Message("control_change", channel=c, control=93, value=h)]
        L = self.length * TPQ
        ev = [(t + i * L, on, c, n, v) for i in range(loops) for t, on, c, n, v in self.ev]
        last = 0
        for tick, on, c, n, v in sorted(ev, key=lambda e: (e[0], e[1])):
            tr.append(mido.Message("note_on" if on else "note_off", channel=c, note=n, velocity=v, time=tick - last))
            last = tick
        tr.append(mido.MetaMessage("end_of_track", time=loops * L + 4 * TPQ - last))
        mid.save(path)


def melody(s, ch, bars, start, vel=96, step=0.5, octave=0, swing=0.0):
    """bars: list of strings of tokens per bar; 'A4' note, '-' hold, '.' rest. step = beats per token."""
    b = start
    for bar in bars:
        toks = bar.split()
        for i, tk in enumerate(toks):
            if tk in "-.":
                continue
            n = 1
            while i + n < len(toks) and toks[i + n] == "-":
                n += 1
            sw = swing if i % 2 else 0
            accent = 8 if (i * step) % 2 == 0 else 0
            s.note(ch, m(tk) + octave, b + i * step + sw, n * step * 0.92, vel + accent)
        b += len(toks) * step


def render(song, out, name, tail_db=-60):
    d = pathlib.Path(out)
    mid, wav = d / f"{name}.mid", d / f"_{name}.wav"
    song.save(mid)
    subprocess.run(["fluidsynth", "-ni", "-q", "-g", "0.6", "-R", "1", "-C", "1", "-F", str(wav), "-r", str(SR), SF2, str(mid)], check=True, capture_output=True)
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(wav), "-f", "f32le", "-ac", "2", "-ar", str(SR), "-"], capture_output=True, check=True).stdout
    a = np.frombuffer(raw, np.float32).reshape(-1, 2)
    L = round(song.length * 60 / song.bpm * SR)
    loop = a[L:2 * L].copy()
    if len(loop) < L:
        loop = np.vstack([loop, np.zeros((L - len(loop), 2), np.float32)])
    loop *= 10 ** (-3 / 20) / max(1e-9, np.abs(loop).max())   # peak -3 dB
    loop.astype(np.float32).tofile(d / "_x.f32")
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "2", "-i", str(d / "_x.f32"), "-c:a", "libvorbis", "-q:a", "2", str(d / f"{name}.ogg")], check=True)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "2", "-i", str(d / "_x.f32"), "-c:a", "libmp3lame", "-q:a", "4", str(d / f"{name}.mp3")], check=True)
    wav.unlink()
    (d / "_x.f32").unlink()
    return L / SR


# ---------------------------------------------------------------- comping helpers
def voicing(c, lo=m("A3")):
    """close voicing of chord c starting at or above lo"""
    root, iv, _ = c
    out = []
    for i in iv:
        p = root + i
        while p < lo:
            p += 12
        out.append(p)
    return sorted(out)


def chord_at(cs, beat):
    parts = cs.split()
    return chord(parts[min(len(parts) - 1, int(beat // (4 / len(parts))))])


# ---------------------------------------------------------------- main: bright, bouncy, F major, 104 bpm, A A' B A''
MAIN_A = ["F", "Am", "Bb", "C", "F", "Am", "Gm", "C"]
MAIN_A2 = ["F", "Am", "Bb", "C", "F", "Am", "Gm C", "F"]
MAIN_B = ["Dm", "Bb", "F", "C", "Dm", "Bb", "Gm7", "Csus4 C"]
MEL_A = ["A4 . C5 . F5 - E5 C5", "E5 - - . C5 . A4 .", "D5 . F5 . Bb5 - A5 F5", "G5 - - - . . E5 F5",
         "A5 - G5 F5 E5 . C5 .", "E5 . C5 . A4 - C5 .", "D5 . Bb4 . D5 - F5 E5", "C5 - - - . . . ."]
MEL_A2 = MEL_A[:6] + ["D5 . F5 . E5 - G5 -", "F5 - - - . . C5 D5"]
MEL_B = ["F5 - - E5 D5 - A4 .", "D5 - - C5 Bb4 - F4 .", "A4 . C5 . F5 - - .", "E5 - D5 - C5 - - .",
         "F5 - - G5 A5 - F5 .", "Bb5 - - A5 G5 - F5 .", "G5 - F5 - E5 - D5 .", "F5 - - - E5 - G5 -"]


def main_song():
    s = Song(104)
    s.ch(0, MARIMBA, 112, 40)
    s.ch(1, GLOCK, 52, 60)
    s.ch(2, EP, 70, 45, 30)
    s.ch(3, FBASS, 100, 10)
    s.ch(4, VIBES, 70, 70)
    s.ch(5, STRINGS, 46, 80)
    s.ch(6, KALIMBA, 92, 50)
    s.ch(9, 0, 96, 25)
    form = [("A", MAIN_A, MEL_A), ("A2", MAIN_A2, MEL_A2), ("B", MAIN_B, MEL_B), ("A3", MAIN_A2, MEL_A2)]
    beat = 0
    for sec, chords, mel in form:
        # lead
        if sec == "B":
            melody(s, 4, mel, beat, vel=90)
            melody(s, 0, mel, beat, vel=60, octave=-12)
        else:
            melody(s, 0, mel, beat, vel=92)
            if sec == "A2":
                melody(s, 1, mel, beat, vel=70, octave=12)
            if sec == "A3":
                melody(s, 6, mel, beat, vel=84, octave=12)
        for bi, cs in enumerate(chords):
            b0 = beat + bi * 4
            # electric piano: short off-beat comping (8th upbeats); held chords in B
            if sec == "B":
                for half in (0, 2):
                    for p in voicing(chord_at(cs, half)):
                        s.note(2, p, b0 + half, 1.9, 54)
                for p in voicing(chord_at(cs, 0), m("F3")):
                    s.note(5, p, b0, 3.9, 60)
            else:
                for off in (0.5, 1.5, 2.5, 3.5):
                    for p in voicing(chord_at(cs, off)):
                        s.note(2, p, b0 + off, 0.28, 58 if off in (1.5, 3.5) else 48)
            # bass: root, push on 2-and, fifth, octave pickup
            c0, c2 = chord_at(cs, 0), chord_at(cs, 2)
            bb = 36 + c0[2]
            if sec == "B":
                s.note(3, bb, b0, 1.8, 90)
                s.note(3, 36 + c2[2], b0 + 2, 1.5, 82)
                s.note(3, 36 + c2[0] + 7, b0 + 3.5, 0.45, 70)
            else:
                s.note(3, bb, b0, 0.9, 96)
                s.note(3, bb, b0 + 1.5, 0.45, 78)
                s.note(3, 36 + c2[0] + 7, b0 + 2, 0.9, 86)
                s.note(3, 36 + c2[2] + 12, b0 + 3, 0.45, 74)
                s.note(3, 36 + c2[0] + 7, b0 + 3.5, 0.45, 70)
            # drums: light kit; full on the last A
            full = sec == "A3"
            s.drum(KICK, b0, 96)
            s.drum(KICK, b0 + 2, 88)
            if full or sec == "A2":
                s.drum(KICK, b0 + 2.5, 60)
            for bt in (1, 3):
                s.drum(CLAP if full else STICK, b0 + bt, 84 if full else 72)
            for e in range(8):
                s.drum(HAT, b0 + e * 0.5, 62 if e % 2 else 74)
                if sec != "A":
                    s.drum(SHAKER, b0 + e * 0.5 + 0.25, 40)
            if bi == 0:
                s.drum(CRASH, b0, 70 if sec != "A" else 50)
            if bi == 7 and sec != "A3":   # fill into the next section
                for k, bt in enumerate((3, 3.25, 3.5, 3.75)):
                    s.drum(WOOD, b0 + bt, 60 + k * 8)
        beat += len(chords) * 4
    s.length = beat
    return s


# ---------------------------------------------------------------- title: dreamy music box over harp and strings, 84 bpm
TITLE_CH = ["Fmaj7", "Em7", "Dm7", "C", "Bb", "Am7", "Gm7", "Csus4 C",
            "Fmaj7", "Em7", "Dm7", "Bb", "Gm7", "C", "F", "Csus4 C"]
TITLE_MEL = ["E5 - - F5 G5 - A5 -", "G5 - - - E5 - - -", "F5 - - E5 D5 - C5 -", "E5 - - - . . . .",
             "D5 - - C5 Bb4 - D5 -", "E5 - - - C5 - - -", "D5 - C5 - Bb4 - A4 -", "G4 - - - . . . .",
             "A4 - C5 - E5 - G5 -", "G5 - - - E5 - D5 -", "F5 - - E5 D5 - A4 -", "D5 - - - . . F5 -",
             "Bb5 - A5 - G5 - F5 -", "E5 - - - G5 - - -", "F5 - - - - - - -", ". . . . C5 - - -"]


def title_song():
    s = Song(84)
    s.ch(0, MUSICBOX, 108, 70)
    s.ch(1, HARP, 84, 60)
    s.ch(2, SLOW_STR, 62, 90)
    s.ch(3, ACC_BASS, 70, 30)
    s.ch(4, CELESTA, 50, 80)
    s.ch(9, 0, 60, 30)
    melody(s, 0, TITLE_MEL, 0, vel=88)
    melody(s, 4, TITLE_MEL[8:], 32, vel=60, octave=12)
    for bi, cs in enumerate(TITLE_CH):
        b0 = bi * 4
        c0 = chord_at(cs, 0)
        for p in voicing(c0, m("F3")):
            s.note(2, p, b0, 3.95, 58)
        # harp: rising 8th arpeggio through two octaves
        for half in (0, 2):
            c = chord_at(cs, half)
            tones = voicing(c, m("F3"))
            arp = tones + [t + 12 for t in tones]
            for e in range(4):
                s.note(1, arp[e % len(arp)], b0 + half + e * 0.5, 1.2, 66 + (6 if e == 0 else 0))
        s.note(3, 36 + c0[2], b0, 3.8, 74)
        if bi >= 8:   # second half: a soft heartbeat
            s.drum(KICK, b0, 44)
            s.drum(TRI, b0 + 2, 34)
    s.length = len(TITLE_CH) * 4
    return s


# ---------------------------------------------------------------- fever: hack mode, 140 bpm, D minor -> F, driving
FEVER_CH = ["Dm", "Bb", "F", "C", "Dm", "Bb", "Gm", "A",
            "Dm", "Bb", "F", "C", "Gm", "Bb", "C", "A"]
FEVER_HOOK = ["D5 - D5 F5 - A5 - G5", "F5 - D5 - . . D5 F5", "A5 - A5 C6 - A5 - G5", "E5 - - - . . E5 G5",
              "F5 - F5 A5 - D6 - C6", "Bb5 - A5 - G5 - F5 -", "G5 - Bb5 - D6 - C6 Bb5", "A5 - - - C#6 - E6 -"]


def fever_song():
    s = Song(140)
    s.ch(0, BRASS, 104, 35)
    s.ch(1, MARIMBA, 90, 30)
    s.ch(2, SYNBASS, 104, 10)
    s.ch(3, SQUARE_LEAD, 50, 30)
    s.ch(4, STRINGS, 58, 60)
    s.ch(9, 0, 110, 20)
    melody(s, 0, FEVER_HOOK, 0, vel=96)
    melody(s, 0, FEVER_HOOK, 32, vel=100)
    melody(s, 3, FEVER_HOOK, 32, vel=70, octave=12)
    for bi, cs in enumerate(FEVER_CH):
        b0 = bi * 4
        c = chord_at(cs, 0)
        tones = voicing(c, m("D4"))
        arp = tones + [t + 12 for t in tones] + [tones[1] + 12]
        for e in range(16):   # marimba 16ths
            s.note(1, arp[[0, 1, 2, 3, 4, 3, 2, 1][e % 8]], b0 + e * 0.25, 0.2, 70 + (14 if e % 4 == 0 else 0))
        for e in range(8):   # octave bass 8ths
            s.note(2, 36 + c[2] + (12 if e % 2 else 0), b0 + e * 0.5, 0.4, 100 if e % 2 == 0 else 84)
        for p in voicing(c, m("A3")):
            s.note(4, p, b0, 3.9, 62)
        for bt in range(4):
            s.drum(KICK, b0 + bt, 110)
        for bt in (1, 3):
            s.drum(SNARE, b0 + bt, 100)
            s.drum(CLAP, b0 + bt, 70)
        for e in range(16):
            s.drum(HAT, b0 + e * 0.25, 76 if e % 2 == 0 else 54)
        for bt in (0.5, 1.5, 2.5, 3.5):
            s.drum(OHAT, b0 + bt, 50)
        if bi % 4 == 0:
            s.drum(CRASH, b0, 92)
        if bi % 4 == 3:
            for k in range(4):
                s.drum(SNARE, b0 + 3 + k * 0.25, 70 + k * 10)
    s.length = len(FEVER_CH) * 4
    return s


if __name__ == "__main__":
    out = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".")
    out.mkdir(parents=True, exist_ok=True)
    for name, f in (("title", title_song), ("main", main_song), ("fever", fever_song)):
        sec = render(f(), out, name)
        print(name, round(sec, 1), "s", (out / f"{name}.ogg").stat().st_size // 1024, "KB")
