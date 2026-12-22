"""Imports order set X and q01 (12-22): python3 tools/commissions/import_x.py <dir with q01 q02 q03 q04 q05 x1 x2 x3 x5 .png>
Only the outer magenta (and holes of pure magenta) is keyed, plus a 4 px soft edge around it, so the violet parts of
the art (bug, mutation icons, link ribbons) keep their colour and stay opaque."""
import json, pathlib, sys
import numpy as np
from PIL import Image
from scipy import ndimage

ROOT = pathlib.Path(__file__).resolve().parents[2]; SRC = pathlib.Path(sys.argv[1]); UI = ROOT / "tools/game-page/ui"
ORD = {p["id"]: p for p in json.loads((ROOT / "docs/design/commissions.json").read_text())["pending"]}


def key(img, grey=False):
    a = np.asarray(img.convert("RGB")).astype(float); k = np.minimum(a[..., 0], a[..., 2]) - a[..., 1]
    bg = (k > 215) & (np.abs(a[..., 0] - a[..., 2]) < 45)
    lab, n = ndimage.label(bg); size = np.bincount(lab.ravel()); size[0] = 0; bg = (size >= 60)[lab]
    near = np.ones_like(bg) if grey else ndimage.binary_dilation(bg, iterations=4); al = np.where(near, np.clip((225 - k) / 200, 0, 1), 1.0)
    spill = np.where(near, np.clip(k, 0, None), 0); a[..., 0] -= spill; a[..., 2] -= spill
    return Image.fromarray(np.dstack([a, al * 255]).clip(0, 255).astype(np.uint8), "RGBA")


def tidy(im, share=.0004):   # drop specks, crop
    a = np.asarray(im).copy(); lab, n = ndimage.label(a[..., 3] > 60); s = np.bincount(lab.ravel()); s[0] = 0
    a[..., 3][~ndimage.binary_dilation((s > lab.size * share)[lab], iterations=2)] = 0
    im = Image.fromarray(a); return im.crop(im.getbbox())


def save(im, path, box, q=90, fill=1.0):
    path.parent.mkdir(parents=True, exist_ok=True); w, h = box; s = min(w * fill / im.width, h * fill / im.height)
    im = im.resize((max(1, round(im.width * s)), max(1, round(im.height * s))), Image.LANCZOS)
    c = Image.new("RGBA", box, (0, 0, 0, 0)); c.alpha_composite(im, ((w - im.width) // 2, (h - im.height) // 2)); c.save(path, quality=q, method=6)


for n in ("q01", "q02", "q03", "q04", "q05"):
    im = key(Image.open(SRC / f"{n}.png"))
    if n == "q02":   # one stray magenta hair line the generator left inside the white rim
        a = np.asarray(im).copy().astype(int); r = a[490:610, 200:270]; m = (np.minimum(r[..., 0], r[..., 2]) - r[..., 1]) > 14
        r[m, :3] = r[m, 1:2] * .25 + np.array([250, 240, 238]) * .75; im = Image.fromarray(a.astype(np.uint8))
    save(tidy(im), UI / f"mascot/{n}.webp", (480, 480), 90, .84)

for f, gid, out, px in (("x1", "ui-set-icons", "set", 144), ("x2", "ui-deck-parts", "deckup", 192)):
    g = ORD[gid]; im = key(Image.open(SRC / f"{f}.png"), f == "x2"); a = np.asarray(im); W, H = im.size
    # items may lean over their cell line: give every blob to the cell its centre is in
    lab, n = ndimage.label(ndimage.binary_dilation(a[..., 3] > 60, iterations=2)); com = ndimage.center_of_mass(lab > 0, lab, range(1, n + 1)); own = np.zeros(n + 1, int) - 1
    for i, (y, x) in enumerate(com): own[i + 1] = int(y / H * 3) * 4 + int(x / W * 4)
    for i, it in enumerate(g["items"]):
        b = a.copy(); b[..., 3][own[lab] != i] = 0; c = tidy(Image.fromarray(b), .00005); big = c.width > c.height * 1.8
        box = (px, px) if not big else (px * 2, round(px * 2 * c.height / c.width)); save(c, UI / out / f"{it['id']}.webp", box, 90)
        print(f, it["id"], c.size, box)

# card frames: the plain edge (bottom half mirrored up) can be stretched as a border image; the top ornament is its own piece
def tint(im, stops):
    a = np.asarray(im.convert("RGBA")).astype(float); h, w = a.shape[:2]; t = ((np.mgrid[0:h, 0:w][0] / h + np.mgrid[0:h, 0:w][1] / w) / 2)[..., None]
    c = np.stack([np.interp(t[..., 0], np.linspace(0, 1, len(stops)), [s[k] for s in stops]) for k in range(3)], -1); g = a[..., :3].mean(-1, keepdims=True) / 255
    a[..., :3] = np.where(g > .5, c * np.clip((g - .5) * 2, 0, 1) ** .6 + 255 * .35 * np.clip((g - .94) / .06, 0, 1), c * (.42 + g * .5) * np.where(c[..., 2:] < c[..., :1] * .6, [1.12, .8, .5], 1))   # gold darkens to brown, not olive
    return Image.fromarray(a.clip(0, 255).astype(np.uint8), "RGBA")


for n, stops in (("frame_s3", [(214, 226, 244), (150, 172, 208)]), ("frame_s4", [(255, 224, 120), (244, 166, 24)]), ("frame_s5", [(255, 204, 70), (255, 140, 190), (150, 110, 250), (90, 196, 255)])):
    im = Image.open(UI / f"deckup/{n}.webp").convert("RGBA"); im = im.crop(im.getbbox()); W, H = im.size; half = im.crop((0, H - W // 2, W, H)); body = Image.new("RGBA", (W, W // 2 * 2))
    body.paste(half.transpose(Image.FLIP_TOP_BOTTOM), (0, 0)); body.paste(half, (0, W // 2)); tint(body, stops).resize((180, 180), Image.LANCZOS).save(UI / f"deckup/{n}_edge.webp", quality=90, method=6)
    lo, hi, d = {"frame_s3": (.42, .58, .14), "frame_s5": (.19, .81, .15)}.get(n, (0, 0, 0))
    if d: o = tidy(im.crop((int(W * lo), 0, int(W * hi), int(H * d)))); tint(o, stops[:1] * 2).save(UI / f"deckup/{n}_top.webp", quality=92, method=6)

g = ORD["fx-setplay"]; im = Image.open(SRC / "x3.png").convert("L"); W, H = im.size
for i, it in enumerate(g["items"]):   # light on black -> white with alpha = light, like the other textures in ui/fx
    c = np.asarray(im.crop((round(i % 4 * W / 4), round(i // 4 * H / 2), round((i % 4 + 1) * W / 4), round((i // 4 + 1) * H / 2)))).astype(float)
    y, x = np.mgrid[0:c.shape[0], 0:c.shape[1]]; e = np.minimum.reduce([x, y, c.shape[1] - 1 - x, c.shape[0] - 1 - y]); c = np.clip((c - 6) * 255 / 249, 0, 255) * np.clip(e / 16, 0, 1)
    o = Image.fromarray(np.dstack([np.full(c.shape + (3,), 255), c]).astype(np.uint8), "RGBA").resize((320, 320), Image.LANCZOS); o.save(UI / f"fx/{it['id'].replace('_', '-')}.webp", quality=88, method=6)

Image.open(SRC / "x5.png").convert("RGB").resize((1080, 720), Image.LANCZOS).save(UI / "set/complete.webp", quality=84, method=6)
