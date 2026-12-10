"""Dialogue cuts (img/ui/mascot-f/fNN.webp) from ChatGPT deliveries on the key colour.

  python3 tools/commissions/miru_cuts.py <out_dir> f11=<delivery.png> f12=<delivery.png> ...

Every cut comes out the same way, so cuts can be swapped mid-dialogue without a jump:
  960x1536, head top to soles HEIGHT px, soles on FEET_Y, body centred unless an outstretched arm needs the room.
Cut-out and white rim are miru_cutout's. Floating marks drawn around her (sparkles, emphasis lines) are dropped:
effects come from the game, and a rim around a loose star looks like a sticker.
"""
import os
import sys
import numpy as np
from PIL import Image
from scipy import ndimage

from miru_cutout import key_out, clean, rim

# 12-10: was 720x1152 (figure 1100). Deliveries are ~1640 px tall and the dialogue scene shows her ~1400 device px
# tall on a 3x phone, so the old size was shrunk here and blown up again on the phone (jaggies). Now close to 1:1.
W, H = 960, 1536
HEIGHT = 1466    # head top (hair buns) to soles; leaves room for a hand raised above the head
FEET_Y = 1508    # leaves room under the soles for the rim
EDGE = 28        # px kept clear at the sides for the rim
NEAR = 3         # px; a piece further than this from the body is a floating mark, not part of her


def body_only(img):
    """Keeps the largest piece and whatever touches it within NEAR px (stray hair tips stay, sparkles go)."""
    a = np.asarray(img).copy()
    solid = a[..., 3] > 24
    lab, n = ndimage.label(solid)
    if n > 1:
        sizes = ndimage.sum(solid, lab, range(1, n + 1))
        body = lab == 1 + int(np.argmax(sizes))
        near = ndimage.binary_dilation(body, iterations=NEAR)
        keep = np.isin(lab, np.unique(lab[near & solid]))
        a[..., 3] = np.where(keep, a[..., 3], 0)
    return Image.fromarray(a)


def measure(alpha):
    """Body centre (from the legs), head top (near that centre, so a raised hand does not count) and soles."""
    rows = np.where(alpha.max(axis=1) > 128)[0]
    top, sole = rows.min(), rows.max()
    legs = alpha[int(top + 0.75 * (sole - top)):int(top + 0.9 * (sole - top))] > 128
    centre = int(np.median(np.where(legs)[1]))
    half = int(0.12 * (sole - top))
    band = np.where(alpha[:, max(0, centre - half):centre + half].max(axis=1) > 128)[0]
    return centre, band.min(), sole


def cut(path):
    fig = body_only(clean(key_out(Image.open(path))))
    centre, head, sole = measure(np.asarray(fig)[..., 3])
    s = HEIGHT / (sole - head)
    fig = fig.resize((round(fig.width * s), round(fig.height * s)), Image.LANCZOS)
    out = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    x, y = round(W / 2 - centre * s), round(FEET_Y - sole * s)
    left, _, right, _ = fig.getchannel("A").getbbox()
    x = min(max(x, EDGE - left), W - EDGE - right)   # a far-reaching arm slides the body sideways, never off the canvas
    out.paste(fig, (x, y), fig)
    return rim(out, keep_size=True)


if __name__ == "__main__":
    if len(sys.argv) < 3:
        raise SystemExit(__doc__)
    out_dir = sys.argv[1]
    os.makedirs(out_dir, exist_ok=True)
    for spec in sys.argv[2:]:
        name, path = spec.split("=", 1)
        img = cut(path)
        if img.size != (W, H):
            raise SystemExit(f"{name}: rim grew the canvas to {img.size}; the figure touches the edge")
        img.save(os.path.join(out_dir, name + ".webp"), quality=92, method=6)   # the only lossy step
        print(name, "ok")
