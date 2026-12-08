"""Cut the default title Miru (f11_title.webp) into live layers for the title screen.

Layers (all 720x1440, same box as the still, so a stack at rest equals the still pixel for pixel):
  shadow.webp    the still's soft drop shadow, baked so the page moves it instead of filtering every frame
  hair_l.webp    left long hair below y=380, plus a hidden underlay inpainted under the body (drawn first)
  hair_r.webp    right long hair below y=380, same
  base.webp      the figure without the hair masses and the waving hand; behind the hand it is filled from around
  hand.webp      the waving hand, wrist reaching into the cuff, turned by the page about the wrist
  cuff.webp      the sleeve cuff again, drawn over the hand so the wrist stays inside it while the hand turns
Blink frames are hand-drawn, not generated here: see docs/design/mascot/live/f11-live-pilot.md.
The cut line of both hair masses is horizontal at HAIR_TOP: the page skews them from that line, so it never moves.

Run: python3 tools/mascot-live/build_f11_live.py  (needs Pillow, numpy, opencv-python-headless)
"""
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "tools/game-page/ui/mascot-f/f11_title.webp"
OUT = ROOT / "tools/game-page/ui/mascot-live/f11"
HAIR_TOP = 380   # skew origin of both hair layers (keep in sync with the page: --hair-top)
UNDERLAY = 30    # px of inpainted hair hidden under the body, revealed only while the hair sways (> widest sway)
HAND_SEED = (235, 300)   # a palm pixel: the hand is the region the dark outline closes around it
WRIST_Y = 380            # the hand layer stops here, hidden by the cuff; the page turns it about (247, 365)
CUFF = (195, 340, 310, 430)   # box around the cuff: its pixels, minus the wrist in its opening, go on top

# hair masses: everything inside is hair and nothing is drawn behind it (traced on a 10 px grid)
HAIR_L = [(0, HAIR_TOP), (213, HAIR_TOP), (208, 420), (206, 450), (211, 480), (222, 510), (215, 550), (200, 580),
          (188, 620), (186, 660), (196, 700), (215, 718), (236, 733), (250, 752), (300, 785), (300, 840), (0, 840)]
HAIR_R = [(540, HAIR_TOP), (720, HAIR_TOP), (720, 640), (590, 640), (575, 608), (560, 575), (545, 545),
          (530, 505), (527, 470), (537, 440)]


def poly_mask(size, poly):
    m = Image.new("L", size, 0)
    ImageDraw.Draw(m).polygon(poly, fill=255)
    return np.asarray(m) > 0


def hair_layer(src, alpha, poly):
    """The hair inside poly, plus a band under the body filled from the hair (so a sway never opens a gap)."""
    inside = poly_mask(src.shape[1::-1], poly) & (alpha > 0)
    grown = cv2.dilate(inside.astype(np.uint8), np.ones((2 * UNDERLAY + 1,) * 2, np.uint8)) > 0
    band = grown & ~inside & (alpha > 200)          # only under opaque body pixels, never out into the empty background
    band[:HAIR_TOP] = False
    rgb = np.ascontiguousarray(src[..., :3][..., ::-1])   # BGR for OpenCV
    filled = cv2.inpaint(rgb, (band | ~(inside | band)).astype(np.uint8) * 255, 7, cv2.INPAINT_TELEA)[..., ::-1]
    out = np.zeros_like(src)
    out[inside] = src[inside]
    out[band, :3] = filled[band]
    out[band, 3] = 255
    return out, inside


def hand_mask(src):
    """Palm and fingers: flood fill from the palm up to the dark outline, then grown over the outline and white rim."""
    lum = src[..., :3].astype(int).mean(2)
    dark = cv2.dilate(((lum < 110) & (src[..., 3] > 0)).astype(np.uint8), np.ones((2, 2), np.uint8))
    fill = (1 - dark) * 255
    cv2.floodFill(fill, None, HAND_SEED, 128)
    inside = (fill == 128).astype(np.uint8)
    near = lambda r: cv2.dilate(inside, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * r + 1,) * 2)) > 0
    hand = (near(5) | (near(10) & (lum > 244))) & (src[..., 3] > 0)
    hand[WRIST_Y:] = False
    return hand, inside > 0


def behind(src, mask):
    """What the figure would show under mask, colour and alpha inpainted from around it."""
    m = mask.astype(np.uint8) * 255
    rgb = cv2.inpaint(np.ascontiguousarray(src[..., 2::-1]), m, 9, cv2.INPAINT_TELEA)[..., ::-1]
    alpha = cv2.inpaint(np.ascontiguousarray(src[..., 3]), m, 9, cv2.INPAINT_TELEA)
    return np.dstack([rgb, alpha])


def shadow(alpha):
    """Same look as the still's CSS drop-shadow(0 .3em .5em #4a3a8a30), at this image's scale."""
    a = cv2.GaussianBlur(np.roll(alpha, 19, axis=0).astype(np.float32), (0, 0), 14) * (0x30 / 255)
    out = np.zeros(alpha.shape + (4,), np.uint8)
    out[..., :3] = (0x4a, 0x3a, 0x8a)
    out[..., 3] = np.clip(a, 0, 255)
    return out


def main():
    still = Image.open(SRC).convert("RGBA")
    src = np.asarray(still).copy()
    alpha = src[..., 3]
    OUT.mkdir(parents=True, exist_ok=True)
    Image.fromarray(shadow(alpha)).save(OUT / "shadow.webp", quality=60, alpha_quality=60, method=6)
    base = src.copy()
    for name, poly in (("hair_l", HAIR_L), ("hair_r", HAIR_R)):
        layer, inside = hair_layer(src, alpha, poly)
        Image.fromarray(layer).save(OUT / f"{name}.webp", quality=90, alpha_quality=100, method=6, exact=True)
        base[inside] = 0
    hand, wrist = hand_mask(src)
    cuff = np.zeros(hand.shape, bool)
    x0, y0, x1, y1 = CUFF
    cuff[y0:y1, x0:x1] = True
    cuff &= ~wrist & (src[..., 3] > 0)
    for name, mask in (("hand", hand), ("cuff", cuff)):
        layer = np.zeros_like(src)
        layer[mask] = src[mask]
        Image.fromarray(layer).save(OUT / f"{name}.webp", quality=90, alpha_quality=100, method=6, exact=True)
    base[hand] = behind(base, hand)[hand]
    Image.fromarray(base).save(OUT / "base.webp", quality=90, alpha_quality=100, method=6, exact=True)
    # proof: the stack at rest against the still
    stack = Image.new("RGBA", still.size)
    for name in ("hair_l", "hair_r", "base", "hand", "cuff"):   # shadow left out: the still's is a CSS filter
        stack.alpha_composite(Image.open(OUT / f"{name}.webp").convert("RGBA"))
    pre = lambda a: a[..., :3].astype(np.int16) * a[..., 3:].astype(np.int16) // 255
    diff = np.abs(pre(np.asarray(stack)) - pre(src))
    print("rest stack vs still: mean", round(float(diff.mean()), 3), "p99", float(np.percentile(diff, 99)))
    for f in sorted(OUT.glob("*.webp")):
        print(f.name, f.stat().st_size)


if __name__ == "__main__":
    main()
