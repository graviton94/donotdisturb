"""Cut-out for Miru art: one rule for the canon and for every delivery.

  python3 tools/commissions/miru_cutout.py in <src> <out>     delivery on the key colour -> transparent, cleaned, white rim
  python3 tools/commissions/miru_cutout.py ref <src> <out>    transparent art -> flat on the key colour (the order reference)
  python3 tools/commissions/miru_cutout.py rim <src> <out>    transparent art -> cleaned, white rim

Key colour is magenta #FF00FF: no Miru art uses hues 270-330 deg (measured on both canon images), so nothing of hers
keys out with it. The white rim is the import rule of slice_tachie.py (even white line from a smoothed silhouette),
sized by figure height: 0.3 % (3 px on a 1000 px tall figure, as the F cuts had). Gaps between hair strands stay open.
"""
import sys
import numpy as np
from PIL import Image
from scipy import ndimage

KEY = (255, 0, 255)
RIM = 0.003   # share of the figure height


def key_out(img):
    """Alpha from how far a pixel is from the key; magenta spill pulled out of the soft rim."""
    a = np.asarray(img.convert("RGB")).astype(float)
    r, g, b = a[..., 0], a[..., 1], a[..., 2]
    keyness = np.minimum(r, b) - g                      # 255 on the key; 99.99 % of the canon's pixels <= 21
    alpha = np.clip((140 - keyness) / 110, 0, 1)        # >= 140 gone, <= 30 solid: half-key mixes go half clear
    spill = np.clip(keyness, 0, None)                   # no Miru colour has min(r, b) > g, so any excess is key
    a[..., 0] -= spill; a[..., 2] -= spill
    out = np.dstack([np.clip(a, 0, 255), alpha * 255]).astype(np.uint8)
    return Image.fromarray(out, "RGBA")


def clean(img):
    """Drops haze and specks off the figure: faint alpha goes, and only blobs of a real size survive."""
    a = np.asarray(img).copy()
    al = a[..., 3]
    al[al < 24] = 0
    solid = ndimage.binary_dilation(al >= 160, iterations=3)
    lab, n = ndimage.label(solid)
    if n:
        sizes = ndimage.sum(np.ones_like(lab), lab, range(1, n + 1))
        keep = [i + 1 for i, s in enumerate(sizes) if s >= sizes.max() * 0.004]
        al[~np.isin(lab, keep)] = 0
    a[al == 0, :3] = 0
    a[..., 3] = al
    return Image.fromarray(a)


def figure_height(img):
    ys = np.where(np.asarray(img)[..., 3].max(axis=1) > 128)[0]
    return ys.max() - ys.min()


def rim(img, S=2):
    """Even white line around the outer silhouette (slice_tachie.outline), drawn at 2x and scaled down."""
    px = RIM * figure_height(img)
    ys, xs = np.where(np.asarray(img)[..., 3] > 0)
    margin = min(ys.min(), xs.min(), img.height - 1 - ys.max(), img.width - 1 - xs.max())
    if margin < px + 2:   # grow the canvas only when the rim would not fit
        pad = int(px + 2 - margin) + 1
        img = Image.fromarray(np.pad(np.asarray(img), ((pad, pad), (pad, pad), (0, 0))))
    big = img.resize((img.width * S, img.height * S), Image.LANCZOS)
    al = ndimage.gaussian_filter(np.asarray(big)[..., 3].astype(float) / 255, S * 0.9)
    inside = ndimage.binary_closing(al > 0.5, iterations=int(S * 1.5))
    inside = ndimage.binary_fill_holes(inside) | inside
    line = np.clip(px * S + S * 0.5 - ndimage.distance_transform_edt(~inside), 0, S) / S
    m = Image.fromarray((line * 255).astype(np.uint8)).resize(img.size, Image.LANCZOS)
    w = Image.new("RGBA", img.size, (255, 255, 255, 255)); w.putalpha(m); w.alpha_composite(img)
    return w


def on_key(img):
    bg = Image.new("RGBA", img.size, KEY + (255,)); bg.alpha_composite(img)
    return bg.convert("RGB")


def save(img, path):
    img.save(path, **({"quality": 92} if path.endswith(".webp") else {"optimize": True}))


if __name__ == "__main__":
    mode, src, dst = sys.argv[1:4]
    img = Image.open(src)
    if mode == "in": save(rim(clean(key_out(img))), dst)
    elif mode == "ref": save(on_key(clean(img.convert("RGBA"))), dst)
    elif mode == "rim": save(rim(clean(img.convert("RGBA"))), dst)
    else: raise SystemExit(__doc__)
