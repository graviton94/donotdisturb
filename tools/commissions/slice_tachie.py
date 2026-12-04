"""Cuts the standing-portrait sheets (F0-F4) into one image per cut, keeping every cut on the same scale and eye line.

Usage: python3 tools/commissions/slice_tachie.py [--up <dir>]
Reads docs/design/mascot/sheets/F0..F5.png, writes docs/design/ui-assets/mascot-f/<id>.webp (whole figure on a 1024x2048
canvas, same placement as in the sheet cell) and <id>-calf.webp (the usual dialogue crop: down to mid-calf, soft fade).
--up <dir>: use AI-upscaled cells <dir>/up_<id>.png (made with tools/commissions/esrgan_np.py from the sheet cells;
weights: RealESRGAN_x4plus_anime_6B.pth from the Real-ESRGAN v0.2.2.4 release) instead of the raw sheet cells.
Every cut gets an even white outline (3px at 512 scale, 4px for the title cut f11) built from a smoothed silhouette.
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
W, H = 1024, 2048
K = W / 512   # sizes below are written for the old 512 canvas
import sys
UP = pathlib.Path(sys.argv[sys.argv.index('--up') + 1]) if '--up' in sys.argv else None
OUTLINE = {'f11': 4}   # px at 512 scale; default 3

def clean(cell, min_px=None):
    a = np.asarray(cell).copy()
    al = a[..., 3]
    al[al < 40] = 0
    solid = ndimage.binary_dilation(al >= 160, iterations=3)
    lab, n = ndimage.label(solid)
    if n:
        sizes = ndimage.sum(np.ones_like(lab), lab, range(1, n + 1))
        big = sizes.max()
        keep = [i + 1 for i, s in enumerate(sizes) if s >= (min_px if min_px is not None else max(1500 * (al.shape[0] / 724) ** 2, big * 0.004))]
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
    x0, y0, x1, y1 = [round(v * K) for v in box]
    rgb = a[y0:y1, x0:x1, :3].astype(int); al = a[y0:y1, x0:x1, 3]
    spread = rgb.max(axis=2) - rgb.min(axis=2)   # skin and hair are warm (wide spread); the puff is neutral grey-white
    white = (rgb.min(axis=2) > 205) & (spread < 14) & (al > 0)
    lab, n = ndimage.label(white)
    bg = ndimage.binary_dilation(al < 20, iterations=round(6 * K))   # the puff fades out over a few px of greyer, thinner pixels
    drop = np.zeros_like(white)
    for i in range(1, n + 1):
        c = lab == i
        if (c & bg).any(): drop |= c
    drop = ndimage.binary_dilation(drop, iterations=round(5 * K)) & ((rgb.min(axis=2) > 150) & (spread < 14) | (al < 200))   # take the soft rim too
    al[drop] = 0
    a[y0:y1, x0:x1, 3] = al
    return Image.fromarray(a)

def outline(img, px, S=2):
    """Even white line around the figure: blur the silhouette and cut at half (melts specks and stair steps), close
    pinholes, then draw by distance from the edge with a 1px soft rim, at 2x and scaled down."""
    big = img.resize((img.width * S, img.height * S), Image.LANCZOS)
    al = ndimage.gaussian_filter(np.asarray(big)[..., 3].astype(float) / 255, S * 0.9)
    inside = ndimage.binary_closing(al > 0.5, iterations=int(S * 1.5))
    inside = ndimage.binary_fill_holes(inside) | inside
    line = np.clip(px * S + S * 0.5 - ndimage.distance_transform_edt(~inside), 0, S) / S
    m = Image.fromarray((line * 255).astype(np.uint8)).resize(img.size, Image.LANCZOS)
    w = Image.new("RGBA", img.size, (255, 255, 255, 255)); w.putalpha(m); w.alpha_composite(img)
    return w

def save(img, cid, out=OUT):
    img = img.resize((W, H), Image.LANCZOS)
    if cid in HAZE: img = dehaze(img, HAZE[cid])
    img = outline(img, round(OUTLINE.get(cid, 3) * K))
    img.save(out / f"{cid}.webp", quality=90)
    a = np.asarray(img).copy()
    cut = int(H * CALF); fade = int(H * 0.05)
    ramp = np.linspace(1, 0, fade)[:, None]
    a = a[:cut]; a[cut - fade:, :, 3] = (a[cut - fade:, :, 3] * ramp).astype(np.uint8)
    Image.fromarray(a).save(out / f"{cid}-calf.webp", quality=90)

def cell(cid, raw):
    return Image.open(UP / f"up_{cid}.png").convert("RGBA") if UP and (UP / f"up_{cid}.png").exists() else raw

f0 = Image.open(ROOT / "docs/design/mascot/sheets/F0.png").convert("RGBA")
save(clean(cell("f00", f0)), "f00")
GRID = {1: (3, 2), 2: (3, 2), 3: (3, 2), 4: (3, 2), 5: (2, 1)}   # F5 (12/4): gift and reset-button cuts, 2 side by side
for n, (cols, rows) in GRID.items():
    src = ROOT / f"docs/design/mascot/sheets/F{n}.png"
    if not src.exists(): continue
    s = Image.open(src).convert("RGBA")
    cw, ch = s.width / cols, s.height / rows
    for i in range(cols * rows):
        r, c = divmod(i, cols)
        c = s.crop((round(c * cw), round(r * ch), round((c + 1) * cw), round((r + 1) * ch)))
        save(clean(cell(f"f{n}{i + 1}", c)), f"f{n}{i + 1}")
# cosmetics outfit skins (12/4): docs/design/cosmetics/outfit/alli_outfit_<k>.png, 2 cells (title wave, talk pose)
COS = ROOT / "docs/design/cosmetics/outfit"; COS_OUT = COS / "f"; COS_OUT.mkdir(parents=True, exist_ok=True)
for src in sorted(p for p in COS.glob("alli_outfit_*.png") if not p.stem.endswith("_title2")):
    k = src.stem[len("alli_outfit_"):]
    s = Image.open(src).convert("RGBA"); cw = s.width / 2
    for i, pose in enumerate(("title", "talk")):
        cid = f"{k}_{pose}"
        t2 = COS / f"alli_outfit_{k}_title2.png"   # 12/4 re-commissioned title pose (one full-body image) replaces cell 1
        if pose == "title" and t2.exists():
            save(clean(Image.open(t2).convert("RGBA"), min_px=600), cid, COS_OUT); continue
        save(clean(cell(cid, s.crop((round(i * cw), 0, round((i + 1) * cw), s.height)))), cid, COS_OUT)
# contact sheet of the dialogue crops
tiles = [Image.open(p) for p in sorted(OUT.glob("*-calf.webp"))]
tw, th = 128, int(128 * H * CALF / W)
cs = Image.new("RGBA", (tw * 5, th * ((len(tiles) + 4) // 5)), (40, 44, 60, 255))
for k, t in enumerate(tiles):
    cs.alpha_composite(t.resize((tw, th)), ((k % 5) * tw, (k // 5) * th))
cs.save(OUT / "_contact.png")
print(len(tiles), "cuts")
