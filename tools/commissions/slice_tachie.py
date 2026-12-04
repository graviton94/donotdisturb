"""Cuts the standing-portrait sheets (F0-F4) into one image per cut, keeping every cut on the same scale and eye line.

Usage: python3 tools/commissions/slice_tachie.py
Reads docs/design/mascot/sheets/F0..F4.png, writes docs/design/ui-assets/mascot-f/<id>.webp (whole figure on a 512x1024
canvas, same placement as in the sheet cell) and <id>-calf.webp (the usual dialogue crop: down to mid-calf, soft fade).
Stray haze and coloured specks the generator leaves around the figure are removed: only the figure's own blob and
effect marks of a real size survive.
"""
import json, pathlib
import numpy as np
from PIL import Image
from scipy import ndimage

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "docs/design/ui-assets/mascot-f"; OUT.mkdir(parents=True, exist_ok=True)
CALF = 0.80   # share of the canvas height kept for the dialogue crop (mid-calf on a standing pose)
W, H = 512, 1024

def clean(cell):
    a = np.asarray(cell).copy()
    al = a[..., 3]
    al[al < 40] = 0
    solid = ndimage.binary_dilation(al >= 160, iterations=3)
    lab, n = ndimage.label(solid)
    if n:
        sizes = ndimage.sum(np.ones_like(lab), lab, range(1, n + 1))
        big = sizes.max()
        keep = [i + 1 for i, s in enumerate(sizes) if s >= max(1500, big * 0.004)]
        mask = np.isin(lab, keep)
        al[~mask] = 0
    a[..., 3] = al
    return Image.fromarray(a)

# cuts where the generator left an opaque white puff that is not part of the drawing: (x0, y0, x1, y1) on the 512x1024 cut
HAZE = {"f32": (350, 255, 485, 385),   # smoke puff between the flying phone and the open hand
        "f35": (140, 5, 275, 70)}      # glow fill inside the dizzy halo above her head

def dehaze(img, box):
    """Inside box, removes near-white, colourless areas that touch the transparent background. Line art separates
    the real white parts (phone screen, hair, sleeves) from the background, so they never touch it and stay."""
    a = np.asarray(img).copy()
    x0, y0, x1, y1 = box
    rgb = a[y0:y1, x0:x1, :3].astype(int); al = a[y0:y1, x0:x1, 3]
    spread = rgb.max(axis=2) - rgb.min(axis=2)   # skin and hair are warm (wide spread); the puff is neutral grey-white
    white = (rgb.min(axis=2) > 205) & (spread < 14) & (al > 0)
    lab, n = ndimage.label(white)
    bg = ndimage.binary_dilation(al < 20, iterations=6)   # the puff fades out over a few px of greyer, thinner pixels
    drop = np.zeros_like(white)
    for i in range(1, n + 1):
        c = lab == i
        if (c & bg).any(): drop |= c
    drop = ndimage.binary_dilation(drop, iterations=5) & ((rgb.min(axis=2) > 150) & (spread < 14) | (al < 200))   # take the soft rim too
    al[drop] = 0
    a[y0:y1, x0:x1, 3] = al
    return Image.fromarray(a)

def save(img, cid):
    img = img.resize((W, H), Image.LANCZOS)
    if cid in HAZE: img = dehaze(img, HAZE[cid])
    img.save(OUT / f"{cid}.webp", quality=92)
    a = np.asarray(img).copy()
    cut = int(H * CALF); fade = int(H * 0.05)
    ramp = np.linspace(1, 0, fade)[:, None]
    a = a[:cut]; a[cut - fade:, :, 3] = (a[cut - fade:, :, 3] * ramp).astype(np.uint8)
    Image.fromarray(a).save(OUT / f"{cid}-calf.webp", quality=90)

f0 = Image.open(ROOT / "docs/design/mascot/sheets/F0.png").convert("RGBA")
save(clean(f0), "f00")
for n in range(1, 5):
    s = Image.open(ROOT / f"docs/design/mascot/sheets/F{n}.png").convert("RGBA")
    cw, ch = s.width / 3, s.height / 2
    for i in range(6):
        r, c = divmod(i, 3)
        cell = s.crop((round(c * cw), round(r * ch), round((c + 1) * cw), round((r + 1) * ch)))
        save(clean(cell), f"f{n}{i + 1}")
# contact sheet of the dialogue crops
tiles = [Image.open(p) for p in sorted(OUT.glob("*-calf.webp"))]
tw, th = 128, int(128 * H * CALF / W)
cs = Image.new("RGBA", (tw * 5, th * ((len(tiles) + 4) // 5)), (40, 44, 60, 255))
for k, t in enumerate(tiles):
    cs.alpha_composite(t.resize((tw, th)), ((k % 5) * tw, (k // 5) * th))
cs.save(OUT / "_contact.png")
print(len(tiles), "cuts")
