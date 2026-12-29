"""Puts the 12-27 drawings where the page looks for them: python3 tools/commissions/import_1227.py <dir>
Files (png, jpg or webp) by order name: y1 aa1 ac1 ac2 ad (sheets) and r01.. t01 j09 s01 b09 .. (one drawing each).
Whatever is missing is skipped, and the page keeps its code-drawn version. Then rebuild the page."""
import pathlib, sys
import numpy as np
from PIL import Image
from scipy import ndimage

ROOT = pathlib.Path(__file__).resolve().parents[2]; SRC = pathlib.Path(sys.argv[1]); UI = pathlib.Path(sys.argv[2]) if len(sys.argv) > 2 else ROOT / "tools/game-page/ui"
FRAMES = ["lv20", "lv40", "lv60", "lv90", "lv120", "rank_top100", "rank_top10", "rank_first"]
# sheet: columns, rows, [(target, px, how)]; "cell" keeps the grid cell so the hole stays centred, "fit" crops, "floor" crops and keeps the size and the ground line
SHEETS = {
    "y1": (4, 2, [(f"league/league_{i}", 256, "fit") for i in range(8)]),
    "aa1": (3, 2, [(f"cup/c{i}", 192, "floor") for i in range(1, 7)]),
    "ac1": (4, 2, [(f"frame/{n}", 256, "cell") for n in FRAMES]),
    "ac2": (3, 2, [(f"mascot/pf{i}", 480, "floor") for i in range(1, 7)]),
    "ad": (3, 2, [("frame/ultra", 256, "cell")] + [(f"medal/m{i}", 96, "fit") for i in (1, 2, 3, 4, 0)]),
}
SINGLE = "r01 r02 r03 t01 j09 s01 b09 b02 d01 d02 a02 a04 g09 d04 a03 a07 a08 a09 b01 b03 b06 c10 g04 g06 g07 p01 c07 v01 v02 v03 v04 v05 v06 v07 u01 u02 u03 u04 u05".split()


def key(img, girl=False):
    """girl: slivers of the background between her locks go too (not for s01, whose apron is violet). Flat magenta touching the edge or filling a hole goes, with a soft 4 px rim; violet inside the drawing stays."""
    if img.mode == "RGBA" and (np.asarray(img)[..., 3] < 16).mean() > .2: return img
    a = np.asarray(img.convert("RGB")).astype(float); k = np.minimum(a[..., 0], a[..., 2]) - a[..., 1]
    lab, _ = ndimage.label((k > 215) & (np.abs(a[..., 0] - a[..., 2]) < 45)); size = np.bincount(lab.ravel()); size[0] = 0; hit = (size >= 60)[lab]
    if girl: hit |= ndimage.binary_opening((k > 95) & (np.abs(a[..., 0] - a[..., 2]) < 60))
    near = ndimage.binary_dilation(hit, iterations=4); alpha = np.where(near, np.clip((225 - k) / 200, 0, 1), 1.0)
    spill = np.where(near, np.clip(k, 0, None), 0); a[..., 0] -= spill; a[..., 2] -= spill
    return Image.fromarray(np.dstack([a, alpha * 255]).clip(0, 255).astype(np.uint8), "RGBA")


def tidy(im):
    a = np.asarray(im).copy(); lab, _ = ndimage.label(a[..., 3] > 60); s = np.bincount(lab.ravel()); s[0] = 0
    a[..., 3][~ndimage.binary_dilation((s > lab.size * .0004)[lab], iterations=2)] = 0
    return Image.fromarray(a)


def put(im, name, px, scale=None, floor=False):
    s = scale or px / max(im.size); im = im.resize((max(1, round(im.width * s)), max(1, round(im.height * s))), Image.LANCZOS)
    c = Image.new("RGBA", (px, px), (0, 0, 0, 0)); c.alpha_composite(im, ((px - im.width) // 2, px - im.height if floor else (px - im.height) // 2))
    p = UI / f"{name}.webp"; p.parent.mkdir(parents=True, exist_ok=True); c.save(p, quality=90, method=6); print("->", name, px)


def find(n): return next((p for e in ("png", "webp", "jpg", "jpeg") for p in SRC.glob(f"{n}.{e}")), None)


for n, (cols, rows, items) in SHEETS.items():
    f = find(n)
    if not f: print("missing", n); continue
    im = key(Image.open(f), n == "ac2"); W, H = im.size; cells = []
    for i in range(len(items)): x, y = i % cols, i // cols; cells.append(tidy(im.crop((round(x * W / cols), round(y * H / rows), round((x + 1) * W / cols), round((y + 1) * H / rows)))))
    boxes = [c.getbbox() for c in cells]
    big = max(max(b[2] - b[0], b[3] - b[1]) for b, it in zip(boxes, items) if b and it[2] == "floor") if any(b and it[2] == "floor" for b, it in zip(boxes, items)) else 1
    for c, b, (name, px, how) in zip(cells, boxes, items):
        if not b: print("empty cell", name); continue
        if how == "cell": put(c, name, px)
        elif how == "floor": put(c.crop(b), name, px, px / big, True)
        else: put(c.crop(b), name, px)
for n in SINGLE:
    f = find(n)
    if not f: print("missing", n); continue
    im = tidy(key(Image.open(f), n != "s01")); im = im.crop(im.getbbox()); s = min(480 * .92 / im.width, 480 * .92 / im.height); put(im, f"mascot/{n}", 480, s)
