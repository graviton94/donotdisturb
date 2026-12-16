"""Background music, composed as MIDI and rendered with a General MIDI soundfont into seamless ogg loops.
  python3 tools/game-page/bgm_compose.py OUT_DIR [GUITAR_DIR]   (needs fluidsynth + FluidR3_GM.sf2, ffmpeg, mido, numpy)
GUITAR_DIR is a checkout of github.com/sfzinstruments/karoryfer.black-and-green-guitars (CC0); the fever's rhythm guitar is
built from its "black" staccato and twang samples (E2-B3), distorted and double-tracked here. Without it the fever renders without guitar.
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
    a = np.frombuffer(raw, np.float32).reshape(-1, 2).copy()
    L = round(song.length * 60 / song.bpm * SR)
    if getattr(song, "guitar", None) and GUITAR:
        g = guitar_stem(song, len(a))
        a += g * (np.sqrt((a ** 2).mean()) * song.guitar_level / max(1e-9, np.sqrt((g ** 2).mean())))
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


# ---------------------------------------------------------------- CC0 guitar sampler (Karoryfer Black and Green Guitars)
GUITAR = None
PC_NAMES = ["c", "db", "d", "eb", "e", "f", "gb", "g", "ab", "a", "bb", "b"]
_gcache = {}


def _ff(x, filters):
    """run a mono float32 array through an ffmpeg audio filter chain"""
    out = subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-", "-af", filters, "-f", "f32le", "-"],
                         input=x.astype(np.float32).tobytes(), capture_output=True, check=True).stdout
    return np.frombuffer(out, np.float32).copy()


def _gsample(kind, midi, rr):
    n = min(max(midi, 40), 59)
    name = f"{PC_NAMES[n % 12]}{n // 12}"
    f = pathlib.Path(GUITAR) / "Samples/black" / ("stac" if kind == "stac" else "ord") / (f"staccato_{name}_rr{rr}.wav" if kind == "stac" else f"twang_{name}_f_rr{rr}.wav")
    if (f, midi) not in _gcache:
        raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(f), "-ac", "1", "-ar", str(SR), "-f", "f32le", "-"], capture_output=True, check=True).stdout
        x = np.frombuffer(raw, np.float32)
        if midi != n:   # outside the fetched range: resample
            r = 2 ** ((midi - n) / 12)
            x = np.interp(np.arange(0, len(x) - 1, r), np.arange(len(x)), x).astype(np.float32)
        _gcache[(f, midi)] = x
    return _gcache[(f, midi)]


def guitar_stem(song, total):
    """song.guitar: [(beat, notes, beats, kind, vel)] per loop -> distorted, double-tracked stereo stem for `total` samples (2 loops)"""
    spb = 60 / song.bpm
    L = song.length * spb
    tracks = []
    for rr, delay in ((1, 0.0), (2, 0.009)):
        x = np.zeros(total, np.float32)
        for loop in (0, 1):
            for beat, notes, beats, kind, vel in song.guitar:
                t0 = int((loop * L + beat * spb + delay) * SR)
                n = int((beats * spb + .02) * SR)
                for k, midi in enumerate(notes):
                    smp = _gsample(kind, midi, rr)[:n].copy()
                    fade = min(len(smp), int(.025 * SR))
                    smp[-fade:] *= np.linspace(1, 0, fade)
                    t = t0 + int(k * .004 * SR)   # a tiny strum
                    end = min(total, t + len(smp))
                    if t < total:
                        x[t:end] += smp[:end - t] * (vel / 127)
        x = _ff(x, "highpass=f=110,lowpass=f=7000")
        x = np.tanh(x * 14) * .5 + np.tanh(x * 40) * .5          # two-stage drive
        x = _ff(x, "highpass=f=90,equalizer=f=420:t=q:w=1.2:g=-4,equalizer=f=1700:t=q:w=1:g=5,lowpass=f=5200,lowpass=f=6500")   # cab-ish
        tracks.append(x)
    return np.stack(tracks, 1)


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


# ---------------------------------------------------------------- shared city-pop band (title T1 tone; main uses it too)
CHORDS.update({"m9": (0, 3, 7, 10, 14), "maj9": (0, 4, 7, 11, 14), "9": (0, 4, 7, 10, 14), "13": (0, 4, 10, 14, 21),
               "7b9": (0, 4, 7, 10, 13), "6": (0, 4, 7, 9), "7#5": (0, 4, 8, 10), "7sus4": (0, 5, 7, 10)})
ALTO_SAX, DX_EP, CLEAN_GTR = 65, 5, 27


def rootless(c, lo=m("F3")):
    """upper-structure voicing without the root (the bass plays it), packed into one octave from lo"""
    root, iv, _ = c
    iv = [i for i in iv if i % 12] if len(iv) >= 4 else list(iv)
    out = []
    for i in iv:
        p = root + i
        while p < lo:
            p += 12
        while p >= lo + 12:
            p -= 12
        out.append(p)
    return sorted(set(out))


def each(chords, fn, start=0):
    """fn(beat, length, chord, bar) for every chord; a bar may hold two chords ('Gm7 C9')"""
    for bi, cs in enumerate(chords):
        ps = [chord(x) for x in cs.split()]
        for k, c in enumerate(ps):
            fn(start + bi * 4 + k * 4 / len(ps), 4 / len(ps), c, bi)


def citypop_band(s, chords, start, ep=1, gtr=2, bass=3, pad=None, busy=True):
    """Rhodes push-comping, clean guitar 16th cuts, syncopated fingered bass (and an optional string pad)"""
    def f(b, d, c, bi):
        for p in rootless(c, m("F3")):
            s.note(ep, p, b, d * .45, 62)
            s.note(ep, p, b + d * .62, d * .3, 50)
            if pad is not None:
                s.note(pad, p + 12, b, d * .98, 48)
        if busy:
            for e in range(int(d * 4)):
                if e % 2:
                    for p in rootless(c, m("A3"))[-2:]:
                        s.note(gtr, p, b + e * .25, .12, 58 if e % 4 == 3 else 48)
        bs = 36 + c[2]
        s.note(bass, bs, b, .7, 100)
        s.note(bass, bs + 12, b + .75, .2, 76)
        s.note(bass, bs + 7, b + 1.5, .4, 84)
        if d >= 4:
            s.note(bass, bs, b + 2.5, .4, 86)
            s.note(bass, bs + 10 if 10 in c[1] or 11 not in c[1] else bs + 12, b + 3.5, .4, 74)
    each(chords, f, start)


def citypop_drums(s, bars, start, ride=False, fill_last=True, crash_first=True):
    for bar in range(bars):
        b0 = start + bar * 4
        for bt, v in ((0, 92), (1.75, 64), (2.5, 84)):
            s.drum(KICK, b0 + bt, v)
        for bt in (1, 3):
            s.drum(SNARE, b0 + bt, 76)
        for e in range(8):
            s.drum(RIDE if ride else HAT, b0 + e * .5, 64 if e % 2 else 52)
        s.drum(OHAT, b0 + 3.5, 46)
        if bar == 0 and crash_first:
            s.drum(CRASH, b0, 62)
        if fill_last and bar == bars - 1:
            for k, bt in enumerate((3, 3.25, 3.5, 3.75)):
                s.drum(SNARE, b0 + bt, 52 + k * 9)


# ---------------------------------------------------------------- main: city-pop band, F major, 104 bpm, A A' B A''
MAIN_A = ["Fmaj7", "Am7", "Bbmaj7", "C9", "Fmaj7", "Am7", "Gm7", "C9"]
MAIN_A2 = ["Fmaj7", "Am7", "Bbmaj7", "C9", "Fmaj7", "Am7", "Gm7 C9", "Fmaj7"]
MAIN_B = ["Dm7", "Bbmaj7", "Fmaj7", "C9", "Dm7", "Bbmaj7", "Gm7", "C7sus4 C9"]
MEL_A = ["A4 . C5 . F5 - E5 C5", "E5 - - . C5 . A4 .", "D5 . F5 . Bb5 - A5 F5", "G5 - - - . . E5 F5",
         "A5 - G5 F5 E5 . C5 .", "E5 . C5 . A4 - C5 .", "D5 . Bb4 . D5 - F5 E5", "C5 - - - . . . ."]
MEL_A2 = MEL_A[:6] + ["D5 . F5 . E5 - G5 -", "F5 - - - . . C5 D5"]
MEL_B = ["F5 - - E5 D5 - A4 .", "D5 - - C5 Bb4 - F4 .", "A4 . C5 . F5 - - .", "E5 - D5 - C5 - - .",
         "F5 - - G5 A5 - F5 .", "Bb5 - - A5 G5 - F5 .", "G5 - F5 - E5 - D5 .", "F5 - - - E5 - G5 -"]


def main_song():
    s = Song(104)
    s.ch(0, DX_EP, 100, 45, 20)    # lead: bright DX piano
    s.ch(1, 4, 84, 45, 40)         # Rhodes comp
    s.ch(2, CLEAN_GTR, 62, 40, 30)
    s.ch(3, FBASS, 104, 10)
    s.ch(4, ALTO_SAX, 88, 55)
    s.ch(5, STRINGS, 50, 80)
    s.ch(6, VIBES, 64, 70)
    s.ch(9, 0, 88, 30)
    form = [("A", MAIN_A, MEL_A), ("A2", MAIN_A2, MEL_A2), ("B", MAIN_B, MEL_B), ("A3", MAIN_A2, MEL_A2)]
    beat = 0
    for sec, chords, mel in form:
        if sec == "A":
            melody(s, 0, mel, beat, vel=92)
        elif sec == "A2":
            melody(s, 4, mel, beat, vel=86)
        elif sec == "B":
            melody(s, 6, mel, beat, vel=84)
            melody(s, 0, mel, beat, vel=56, octave=-12)
        else:
            melody(s, 4, mel, beat, vel=84)
            melody(s, 0, mel, beat, vel=70, octave=12)
        citypop_band(s, chords, beat, pad=5 if sec == "B" else None, busy=sec != "B")
        citypop_drums(s, 8, beat, ride=sec == "B", crash_first=sec != "A")
        beat += len(chords) * 4
    s.length = beat
    return s


# ---------------------------------------------------------------- title (T1): city-pop night, 92 bpm, sax over the 4-3-6-5 turnaround
TITLE_A = ["Bbmaj7", "A7", "Dm7", "Cm7 F7", "Bbmaj7", "A7", "Dm9", "Gm7 C7sus4"]
TITLE_B = ["Gm9", "C9", "Fmaj7", "Dm9", "Gm9", "C9", "Am7 D7", "Gm7 C7sus4"]
TITLE_MA = [". . A5 - F5 - D5 C5", "C#5 - - - E5 - G5 -", "F5 - E5 D5 - C5 A4 -", "Bb4 - C5 - Eb5 - D5 -",
            ". . D6 - C6 A5 - F5", "G5 - E5 - C#5 - A4 -", "E5 - - - F5 - A5 -", "Bb5 - A5 - G5 - - -"]
TITLE_MB = ["A5 - - - Bb5 - A5 -", "G5 - - - E5 - D5 -", "E5 - - - C5 - A4 -", "C5 - D5 - E5 - F5 -",
            "D6 - - - C6 - Bb5 -", "A5 - G5 - E5 - D5 -", "C5 - E5 - F#5 - A5 -", "Bb5 - A5 - G5 - F5 -"]


def title_song():
    s = Song(92)
    s.ch(0, ALTO_SAX, 92, 55)
    s.ch(1, 4, 84, 45, 40)
    s.ch(2, CLEAN_GTR, 62, 40, 30)
    s.ch(3, FBASS, 104, 10)
    s.ch(4, STRINGS, 50, 85)
    s.ch(5, DX_EP, 60, 60, 20)
    s.ch(9, 0, 86, 30)
    melody(s, 0, TITLE_MA, 0, vel=84)
    melody(s, 0, TITLE_MB, 32, vel=88)
    melody(s, 5, TITLE_MB, 32, vel=54, octave=12)
    citypop_band(s, TITLE_A, 0)
    citypop_band(s, TITLE_B, 32, pad=4)
    citypop_drums(s, 8, 0, crash_first=False)
    citypop_drums(s, 8, 32, ride=True)
    s.length = 64
    return s


# ---------------------------------------------------------------- fever: hard-rock battle cue, 190 bpm, E minor
# Real (CC0 sampled) distorted rhythm guitar, chopped 16th synth stabs with 32nd stutters, synth brass + saw lead hook,
# picked bass, rock kit with double-kick runs. Nothing from the lobby band. Full from beat 1.
FEVER_CH = ["Em", "C D", "Em", "C D", "Em", "C D", "Em", "B",
            "Am", "B", "C", "D", "Em", "C", "D", "B"]
FEVER_HOOK = ["E5 - G5 - A5 - B5 -", "C6 - B5 - A5 - F#5 -", "G5 - F#5 - E5 - B4 -", "E5 - - - F#5 - - -",
              "E5 - G5 - A5 - B5 -", "E6 - D6 - C6 - D6 -", "B5 - - G5 - - E5 -", "D#6 - - - F#6 - - -",
              "A5 - - C6 - - E6 -", "D#6 - - B5 - - F#5 -", "G5 - - E6 - - C6 -", "D6 - - - F#6 - E6 -",
              "E6 - - D6 B5 - G5 -", "E6 - - - C6 - G5 -", "F#6 - - E6 D6 - A5 -", "B5 - - - D#6 - F#6 -"]
PICK_BASS, SAW_LEAD, POLY = 34, 81, 90
GATE = "x.xxx.x.xx.xx.x."   # 16th chop pattern for the synth stabs


def fever_song():
    s = Song(190)
    s.ch(0, SYNBRASS, 90, 35)
    s.ch(1, SAW_LEAD, 60, 40)
    s.ch(2, POLY, 74, 30)
    s.ch(3, PICK_BASS, 110, 10)
    s.ch(4, STRINGS, 58, 70)
    s.ch(5, SQUARE_LEAD, 46, 40)
    s.ch(9, 0, 112, 20)
    melody(s, 0, FEVER_HOOK, 0, vel=96)
    melody(s, 1, FEVER_HOOK, 0, vel=72, octave=12)
    s.guitar, s.guitar_level = [], .85

    def f(b, d, c, bi):
        climax = bi >= 8
        r = 40 + (c[2] - 4) % 12
        power = (r, r + 7, r + 12)
        n8 = int(d * 2)
        for e in range(n8):   # chug: open accents on 1, the and-of-2 and 4, palm-muted 8ths between
            pos = e % 8
            if pos in (0, 3, 6) or (n8 == 4 and pos == 0):
                s.guitar.append((b + e * .5, power, .48 if pos == 6 else .45, "ord", 120))
            else:
                s.guitar.append((b + e * .5, power[:2], .26, "stac", 100))
            s.note(3, 28 + c[2] + (12 if pos in (3, 7) else 0) if c[2] >= 4 else 40 + c[2], b + e * .5, .4, 108 if pos % 2 == 0 else 88)
        v = voicing(c, m("E4"))
        for e in range(int(d * 4)):   # chopped synth stabs
            if GATE[e % 16] == "x":
                for p in v:
                    s.note(2, p, b + e * .25, .12, 84 if e % 4 == 0 else 66)
        if climax:
            for p in voicing(c, m("B3")):
                s.note(4, p + 12, b, d * .98, 62)
            arp = v + [p + 12 for p in v]
            for e in range(int(d * 4)):
                s.note(5, arp[[0, 1, 2, 3, 4, 5, 4, 2][e % 8]] + 12, b + e * .25, .1, 56)
        if bi in (7, 15) and b % 4 >= 0:   # 32nd stutter on the last beat of each eight
            for k in range(8):
                for p in v:
                    s.note(2, p + 12, b + 3 + k * .125, .07, 60 + k * 6)
    each(FEVER_CH, f)
    for bar in range(16):
        b0 = bar * 4
        double = bar >= 8 and bar % 2 == 1
        for bt in ([e * .25 for e in range(16)] if double else (0, 1.5, 2, 3.5)):
            s.drum(KICK, b0 + bt, 112 if bt % 1 == 0 else 94)
        for bt in (1, 3):
            s.drum(SNARE, b0 + bt, 118)
        for e in range(8):
            s.drum(RIDE if bar >= 8 else HAT, b0 + e * .5, 80 if e % 2 == 0 else 62)
        if bar % 4 == 0:
            s.drum(CRASH, b0, 106)
        if bar % 8 == 7:
            for k in range(8):
                s.drum(SNARE, b0 + 2 + k * .25, 70 + k * 6)
    s.length = 64
    return s


# ---------------------------------------------------------------- fever stingers (one-shots on the music bus)
def stinger_in():
    """0.63 s at 190 bpm: a rising 32nd run and a snare roll into the fever's first downbeat"""
    s = Song(190)
    s.ch(0, SYNBRASS, 84, 40)
    s.ch(1, 4, 80, 40)
    s.ch(9, 0, 110, 30)
    run = [m("E4") + x for x in (0, 3, 7, 10, 12, 15, 19, 22, 24, 27, 31, 34, 36, 39, 43, 46)]
    for k, n in enumerate(run):
        s.note(0, n, k * .125, .12, 60 + k * 3)
        s.drum(SNARE, k * .125, 40 + k * 4)
    s.note(1, m("E3"), 0, 2, 1)   # keeps the render 2 beats long
    s.length = 2
    return s


def stinger_out():
    """0.9 s: a falling run and a soft low hit while the fever loop tape-stops"""
    s = Song(190)
    s.ch(0, SYNBRASS, 76, 50)
    s.ch(1, 30, 96, 20)
    s.ch(9, 0, 100, 40)
    run = [m("E6") - x for x in (0, 2, 5, 9, 12, 14, 17, 21, 24, 26, 29)]
    for k, n in enumerate(run):
        s.note(0, n, k * .125, .12, 84 - k * 4)
    [s.note(1, n, 0, 1.6, 100) for n in (m("E2"), m("B2"), m("E3"))]
    s.drum(KICK, 0, 100)
    s.drum(CRASH, 0, 54)
    s.length = 2
    return s


def render_once(song, out, name, tail=0.6):
    """one-shot render (not a loop): the reverb tail is kept"""
    d = pathlib.Path(out)
    mid, wav = d / f"{name}.mid", d / f"_{name}.wav"
    song.save(mid, loops=1)
    subprocess.run(["fluidsynth", "-ni", "-q", "-g", "0.6", "-R", "1", "-C", "1", "-F", str(wav), "-r", str(SR), SF2, str(mid)], check=True, capture_output=True)
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(wav), "-f", "f32le", "-ac", "2", "-ar", str(SR), "-"], capture_output=True, check=True).stdout
    a = np.frombuffer(raw, np.float32).reshape(-1, 2)[: int((song.length * 60 / song.bpm + tail) * SR)].copy()
    a[-int(.1 * SR):] *= np.linspace(1, 0, int(.1 * SR))[:, None]
    a *= 10 ** (-4 / 20) / max(1e-9, np.abs(a).max())
    a.astype(np.float32).tofile(d / "_x.f32")
    for ext, codec in (("ogg", ["-c:a", "libvorbis", "-q:a", "3"]), ("mp3", ["-c:a", "libmp3lame", "-q:a", "3"])):
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "2", "-i", str(d / "_x.f32")] + codec + [str(d / f"{name}.{ext}")], check=True)
    wav.unlink()
    (d / "_x.f32").unlink()
    return len(a) / SR


if __name__ == "__main__":
    out = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".")
    out.mkdir(parents=True, exist_ok=True)
    GUITAR = sys.argv[2] if len(sys.argv) > 2 else None
    for name, f in (("title", title_song), ("main", main_song), ("fever", fever_song)):
        sec = render(f(), out, name)
        print(name, round(sec, 1), "s", (out / f"{name}.ogg").stat().st_size // 1024, "KB")
    for name, f in (("fever-in", stinger_in), ("fever-out", stinger_out)):
        print(name, round(render_once(f(), out, name), 2), "s")
