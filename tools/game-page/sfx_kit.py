"""Game sound kit v2: every effect rebuilt from CC0 material.
Layers are Kenney CC0 recordings (Interface / Impact / Digital Audio packs, human-made, CC0 1.0)
and short MIDI parts rendered with the FluidR3 General MIDI soundfont (MIT licence).
  python3 tools/game-page/sfx_kit.py KENNEY_DIR OUT_DIR
KENNEY_DIR holds kenney_interface-sounds/, kenney_impact-sounds/, kenney_digital-audio/ (unzipped).
OUT_DIR gets <id>.ogg (the game file) and <id>.mp3 (preview; parametric sounds are previewed as the game plays them)."""
import json, pathlib, subprocess, sys, tempfile
import numpy as np
import sfx_mid as M

SR = 44100
SF2 = "/usr/share/sounds/sf2/FluidR3_GM.sf2"
KDIR = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else None
OUT = pathlib.Path(sys.argv[2]) if len(sys.argv) > 2 else pathlib.Path("sfx-out")
TMP = pathlib.Path(tempfile.mkdtemp())
PACK = {"i": "kenney_interface-sounds", "x": "kenney_impact-sounds", "d": "kenney_digital-audio"}


def load(path, af=None):
    cmd = ["ffmpeg", "-loglevel", "error", "-i", str(path)] + (["-af", af] if af else []) + ["-ac", "1", "-ar", str(SR), "-f", "f32le", "-"]
    return np.frombuffer(subprocess.run(cmd, capture_output=True, check=True).stdout, np.float32).copy()


def k(name, semi=0, gain=1.0, at=0.0, af=None):
    """A Kenney sample, e.g. k('i/pluck_001', semi=3). Pitch moves with speed, like a sampler."""
    pack, base = name.split("/")
    rate = 2 ** (semi / 12)
    f = f"asetrate={int(SR * rate)},aresample={SR}"
    return ("s", KDIR / PACK[pack] / "Audio" / f"{base}.ogg", (f + "," + af) if af else f, gain, at)


def mid(build, gain=1.0, at=0.0):
    """A MIDI part: build(Sfx) adds notes; rendered once with the GM soundfont."""
    return ("m", build, None, gain, at)


def render_mid(build):
    s = M.Sfx()
    build(s)
    name = f"p{abs(hash(build)) % 10**9}"
    s.save(name, tail=0.4, out=TMP)
    wav = TMP / f"{name}.wav"
    subprocess.run(["fluidsynth", "-ni", "-q", "-g", "0.8", "-R", "0", "-F", str(wav), "-r", str(SR), SF2, str(TMP / f"{name}.mid")], capture_output=True, check=True)
    a = load(wav)
    nz = np.nonzero(np.abs(a) > 1e-4)[0]
    return a[nz[0]:] if len(nz) else a


def mix(layers, peak_db=-4.0, max_len=None):
    parts = []
    for kind, src, af, gain, at in layers:
        a = render_mid(src) if kind == "m" else load(src, af)
        parts.append((int(at * SR), a * gain))
    n = max(o + len(a) for o, a in parts)
    out = np.zeros(n, np.float32)
    for o, a in parts:
        out[o:o + len(a)] += a
    # trim the silent tail, short fade so nothing clicks
    nz = np.nonzero(np.abs(out) > np.abs(out).max() * 10 ** (-42 / 20))[0]   # tail ends 42 dB under the peak
    out = out[: (nz[-1] + 1 if len(nz) else n)]
    if max_len:
        out = out[: int(max_len * SR)]
    fade = min(len(out), int((0.08 if max_len else 0.02) * SR))
    out[-fade:] *= np.linspace(1, 0, fade)
    pk = np.abs(out).max() or 1
    return out * (10 ** (peak_db / 20) / pk)


def write(a, path, fmt):
    raw = TMP / "x.f32"
    a.astype(np.float32).tofile(raw)
    codec = ["-c:a", "libvorbis", "-q:a", "3"] if fmt == "ogg" else ["-c:a", "libmp3lame", "-q:a", "3"]
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", str(raw)] + codec + [str(path)], check=True)


def seq(a, steps):
    """Preview a parametric sound the way the game plays it: [(at, semitones, gain)]."""
    parts = []
    for at, semi, g in steps:
        r = 2 ** (semi / 12)
        idx = np.arange(0, len(a) - 1, r)
        parts.append((int(at * SR), np.interp(idx, np.arange(len(a)), a) * g))
    n = max(o + len(x) for o, x in parts)
    out = np.zeros(n, np.float32)
    for o, x in parts:
        out[o:o + len(x)] += x
    return out * (0.7 / max(1e-9, np.abs(out).max()))


# ---------- MIDI parts ----------
P = M.PENTA


def kal(notes, step=0.07, vel=90, dur=0.12, prog=M.KALIMBA, ch=0):
    def b(s):
        s.prog(ch, prog)
        for i, n in enumerate(notes):
            s.note(ch, n, i * step, dur, vel)
    return b


def chord(notes, dur=0.6, vel=70, prog=M.VIBES, at=0.0, ch=0):
    def b(s):
        s.prog(ch, prog)
        for n in notes:
            s.note(ch, n, at, dur, vel)
    return b


def pop_part(i):
    def b(s):
        s.prog(0, M.KALIMBA).prog(1, M.PIZZ)
        n = P[i - 1]
        s.note(0, n, 0, 0.07, 82 + i * 3).note(1, M.m(n) - 12, 0, 0.05, int((82 + i * 3) * 0.45))
    return b


def ring_part(s):
    s.prog(0, M.MARIMBA)
    for r in range(2):
        for i, n in enumerate(("E5", "G5", "E5", "G5")):
            s.note(0, n, r * 0.62 + i * 0.07, 0.07, 92)


def fail_part(s):
    s.prog(0, M.MARIMBA).prog(1, M.KALIMBA)
    for i, n in enumerate(("E5", "D5", "C5", "A4")):
        s.note(0, n, i * 0.16, 0.14 if i < 3 else 0.5, 84).note(1, n, i * 0.16, 0.12, 50)


def pad_part(s):
    s.prog(0, 89)  # warm pad
    for n in ("C4", "G4", "C5", "E5"):
        s.note(0, n, 0, 2.2, 52)


# ---------- recipes: id -> (layers, peak dB, preview steps or None) ----------
R = {}
for i in range(1, len(P) + 1):
    R[f"pop-{i}"] = ([mid(pop_part(i))], -5, None)

R.update({
    # board feel
    "chip": ([k("i/tick_002", semi=2, gain=.8)], -18, [(i * .07, i, 1) for i in range(8)]),
    "mult": ([mid(kal(["E5", "B5"], step=.05, vel=80)), k("i/select_002", gain=.4)], -9, [(i * .22, i * 2, 1) for i in range(4)]),
    "whoosh": ([k("i/maximize_006", gain=.9)], -12, None),
    "payoff": ([k("x/impactPunch_medium_000", gain=.9), mid(kal(["C5", "E5", "G5", "C6", "E6"], step=.04, vel=96)), mid(chord(["C4", "G4", "E5"], dur=.6, vel=60), at=.04)], -3, None),
    "coin": ([k("i/glass_001", semi=5, gain=.7)], -19, [(i * .06, i * 1.3, .5 + i * .04) for i in range(12)]),
    "land": ([k("x/impactSoft_medium_000", gain=1), k("i/drop_002", gain=.35)], -5, None),
    "unit": ([k("x/impactPlate_heavy_000", gain=.7), mid(kal(["C5", "G5", "C6", "E6", "G6", "C7"], step=.055, vel=100, prog=M.GLOCK)), mid(chord(["C4", "E4", "G4", "C5"], dur=.9, vel=64, prog=M.BRASS), at=.05)], -3, None),
    "wave": ([k("x/impactPunch_heavy_001", gain=1), k("i/maximize_008", gain=.6)], -3, None),
    "badge": ([k("i/confirmation_001", gain=1)], -11, None),
    "snap": ([k("i/click_002", gain=1)], -12, None),
    "snapback": ([k("i/switch_002", gain=1)], -16, None),
    "thud": ([k("x/impactSoft_heavy_000", gain=1)], -6, None),
    "key": ([k("i/tick_001", semi=2, gain=1), k("i/click_003", gain=.5)], -19, [(i * .052, (i * 5) % 3, 1) for i in range(10)]),
    # events
    "beep": ([k("i/bong_001", semi=12, gain=1, af="atrim=0:0.09")], -16, [(sum(.19 - j * .018 for j in range(i)), i, 1) for i in range(8)]),
    "boil": ([k("i/scratch_003", semi=-12, gain=1, af="lowpass=f=1400"), k("x/impactSoft_heavy_001", gain=.6)], -4, None),
    "steam": ([k("i/scratch_005", semi=5, gain=1, af="highpass=f=2500"), k("i/minimize_004", gain=.4, at=.1)], -5, None),
    "stamp": ([k("x/impactPlate_heavy_000", gain=1), k("x/impactPunch_heavy_000", gain=.8)], -3, None),
    "siren": ([k("i/error_004", semi=3, gain=1, at=t) for t in (0, .56, 1.12)], -12, None),
    "drill": ([k("x/impactWood_light_001", semi=2, gain=1)], -5, [(i * .11, [0, 2, 4, 7, 9, 12, 14, 16][i], 1) for i in range(8)]),
    "glitch": ([k("i/glitch_002", gain=1), k("i/glitch_004", gain=.6, at=.12)], -12, None),
    "powerDown": ([k("i/minimize_009", gain=1), k("d/lowDown", gain=.35)], -6, None),
    "boot": ([k("i/maximize_004", gain=.7), mid(kal(["G4", "D5", "G5", "B5"], step=.08, vel=92), at=.1)], -5, None),
    "ring": ([mid(ring_part)], -12, None),
    "smash": ([k("x/impactGlass_heavy_000", gain=1), k("x/impactGlass_medium_002", gain=.6, at=.06)], -3, None),
    "heart": ([k("x/impactSoft_heavy_002", gain=1, af="lowpass=f=600"), k("x/impactSoft_heavy_003", gain=.7, at=.17, af="lowpass=f=600")], -4, None),
    "zap": ([k("d/zap1", gain=.7), k("i/maximize_009", gain=.5, at=.1)], -6, None),
    "reel": ([k("i/tick_001", semi=7, gain=1)], -26, [(i * .06, 0, 1) for i in range(14)]),
    "jackpot": ([k("x/impactPunch_medium_001", gain=.8), mid(kal(["C5", "E5", "G5", "C6", "E6", "G6", "C7"], step=.06, vel=100, prog=M.GLOCK)), mid(chord(["C4", "G4", "C5", "E5"], dur=1.1, vel=70, prog=M.BRASS), at=.42)] + [k("i/glass_001", semi=8 + j, gain=.35, at=.45 + j * .07) for j in range(5)], -3, None),
    "fail": ([mid(fail_part)], -12, None),
    "pad": ([mid(pad_part)], -9, None),
    "soft": ([k("i/drop_001", gain=1)], -22, None),
    # reward popups
    "aq-spot": ([k("i/glass_002", gain=.6), mid(kal(["E6", "B6", "E7"], step=.09, vel=88, prog=M.GLOCK))], -8, None),
    "aq-tier": ([k("i/maximize_007", gain=.7), mid(kal(["C5", "E5", "G5", "C6"], step=.05, vel=96, prog=M.GLOCK), at=.28), k("x/impactSoft_heavy_000", gain=.7, at=.28)], -3, None),
    "aq-stars": ([k("i/glass_003", semi=s, gain=.8, at=t) for t, s in ((0, 0), (.13, 3), (.26, 7))] + [mid(kal(["C7"], vel=80, prog=M.CELESTA), at=.42)], -8, None),
    "aq-bolt": ([k("d/zap2", gain=.6), k("x/impactPunch_heavy_002", gain=.9, at=.02)], -3, None),
    "aq-charge": ([k("i/maximize_005", gain=.7), mid(kal(["E5", "A5", "E6"], step=.09, vel=90), at=.4)], -9, None),
    "aq-card": ([k("i/scroll_002", gain=.8), mid(kal(["C7", "G6", "E6", "C6"], step=.045, vel=80, prog=M.CELESTA), at=.12)], -11, None),
    "aq-voucher": ([k("x/impactPlate_light_000", gain=.8), mid(kal(["G6", "D7"], step=.08, vel=90, prog=M.GLOCK), at=.14)], -3, None),
    "aq-warp": ([k("i/maximize_009", gain=.9), mid(kal(["C6"], vel=88, prog=M.GLOCK), at=.5)], -12, None),
    "aq-crown": ([k("x/impactPunch_heavy_000", gain=.9), mid(kal(["G4", "C5", "E5", "G5"], step=.12, vel=100, prog=M.BRASS, dur=.35)), mid(chord(["C6", "E6", "G6", "C7"], dur=1.0, vel=72, prog=M.GLOCK), at=.48)], -3, None),
    "aq-mut": ([mid(kal(["C5", "D5", "E5", "F#5", "G#5", "A#5", "C6"], step=.05, vel=80)), k("i/glass_004", gain=.5, at=.34)], -13, None),
    "aq-unlock": ([k("i/switch_003", gain=.9), k("i/switch_005", gain=.9, at=.07), k("x/impactMetal_light_002", gain=.5, at=.07), mid(kal(["G6", "C7"], step=.08, vel=92, prog=M.GLOCK), at=.18)], -3, None),
    "aq-record": ([k("x/impactPunch_medium_000", gain=.6, at=.38)] + [k("i/glass_001", semi=j, gain=.3, at=j * .045) for j in range(8)] + [mid(chord(["C5", "G5", "C6", "E6"], dur=.9, vel=80, prog=M.GLOCK), at=.38)], -3, None),
    "aq-rays": ([k("i/confirmation_002", gain=1)], -11, None),
    # cosmetic pop sounds (same pitch steps as the chain pop)
    "cb-pixel_tones": ([k("d/pepSound1", gain=.8, af="atrim=0:0.12")], -12, [((i - 1) * .15, [0, 2, 4, 7, 9][i - 1], 1) for i in range(1, 6)]),
    "cb-type_keys": ([k("i/click_005", gain=1), k("x/impactWood_light_000", gain=.4)], -8, [((i - 1) * .15, [0, 2, 4, 7, 9][i - 1], 1) for i in range(1, 6)]),
    "cb-bubble_wrap": ([k("i/drop_003", semi=-3, gain=1)], -8, [((i - 1) * .15, [0, 2, 4, 7, 9][i - 1], 1) for i in range(1, 6)]),
})

if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    meta = {}
    for sid, (layers, pk, steps) in R.items():
        a = mix(layers, pk, max_len=.35 if sid.startswith("pop-") else None)
        write(a, OUT / f"{sid}.ogg", "ogg")
        write(seq(a, steps) * (10 ** (pk / 20) / 0.7) if steps else a, OUT / f"{sid}.mp3", "mp3")
        meta[sid] = round(len(a) / SR, 2)
    pops = [mix([mid(pop_part(i))], -5, max_len=.35) for i in range(1, len(P) + 1)]
    run = np.zeros(int((.13 * len(pops) + 1) * SR), np.float32)
    for i, a in enumerate(pops):
        o = int(i * .13 * SR)
        run[o:o + len(a)] += a
    write(run[: int((.13 * len(pops) + .4) * SR)] / max(1, np.abs(run).max() / .6), OUT / "pop-run.mp3", "mp3")
    (OUT / "kit.json").write_text(json.dumps(meta, indent=1))
    print(len(meta), "sounds", sum(p.stat().st_size for p in OUT.glob("*.ogg")) // 1024, "KB ogg")
