"""Title-loop frames (img/ui/title-loop/*.webp) from the deliveries in docs/design/mascot/title-loop/raw.

  python3 tools/commissions/title_frames.py [name ...]

Every delivery is 887x1774 on the key colour. Frames are swapped by hard cuts, so each one is shifted to stand where
l1 stands: lowest sole on l1's sole line, figure centre (median across the skirt hem and thighs) on l1's centre. No scaling: the
deliveries already share l1's scale. l2 (the burst, she hops) keeps its own height. Cut-out and rim are miru_cutout's.
"""
import os
import numpy as np
from PIL import Image

from miru_cutout import key_out, clean, rim

ROOT = os.path.join(os.path.dirname(__file__), "..", "..")
RAW = os.path.join(ROOT, "docs/design/mascot/title-loop/raw")
OUT = os.path.join(ROOT, "tools/game-page/ui/title-loop")
FRAMES = {"m1": "M1", "f2": "F2", "f2b": "F2B", "m2": "M2", "f3": "F3", "f3b": "F3B", "b1": "B1", "b2": "B2"}   # b1/b2: l1/f2 with eyes shut (eye patch only)


def place(img):
    a = np.asarray(img.convert("RGB")).astype(int)
    body = np.minimum(a[..., 0], a[..., 2]) - a[..., 1] < 120          # not key colour
    rows = np.where(body.any(axis=1))[0]
    top, bot = rows.min(), rows.max()
    hips = body[int(top + .55 * (bot - top)):int(top + .65 * (bot - top))]   # skirt hem and thighs: arms, hair and a crossed step do not move it
    return bot, int(np.median(np.where(hips)[1]))


if __name__ == "__main__":
    sole, centre = place(Image.open(os.path.join(RAW, "L1.png")))
    import sys
    for name, src in FRAMES.items():
        if sys.argv[1:] and name not in sys.argv[1:]:
            continue
        img = Image.open(os.path.join(RAW, src + ".png")).convert("RGB")
        s, c = place(img)
        moved = Image.new("RGB", img.size, (255, 0, 255))
        moved.paste(img, (centre - c, sole - s))
        out = rim(clean(key_out(moved)), keep_size=True)
        out.save(os.path.join(OUT, name + ".webp"), quality=92, method=6)
        print(name, "shift", centre - c, sole - s)
