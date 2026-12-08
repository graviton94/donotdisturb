"""Build the title Miru (v2) still and its live layers from the commissioned art.

Source: docs/design/mascot/live/title-v2/ (form B of the commission standard: one edit base on white, 887x1774,
plus same-canvas variants that change one thing each, e.g. mouth_o.webp).

Output, all 720x1440 RGBA in the same box, so the stack at rest equals the still:
  ui/mascot-f/title_v2.webp           the still (shown first, and for reduce-motion or a failed load)
  ui/mascot-live/title-v2/
    shadow    the still's drop shadow, baked so the page moves it instead of filtering every frame
    hair_l/r  long hair below HAIR_TOP, with an inpainted underlay hidden under the body
    base      the figure without the hair masses and the waving hand; behind the hand is filled from around
    hand      the waving hand, wrist reaching into the cuff, turned by the page about the wrist
    cuff      the sleeve cuff again, drawn over the hand so the wrist stays inside it
    mouth_*   one patch per other mouth, only around the mouth, laid over base
    eye_*     one patch per eye variant, only around each eye, laid over base (base has open eyes)
The rest face (REST) is baked into the still and base; the edit base's own mouth becomes a patch like any other.
Behind the hand, base shows the no_hand variant; without it, the area is inpainted from around.

Run: python3 tools/mascot-live/build_title_live.py   (Pillow, numpy, opencv-python-headless)
Then python3 tools/game-page/build.py. Coordinates below are in the 720x1440 output.
"""
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "docs/design/mascot/live/title-v2"
STILL = ROOT / "tools/game-page/ui/mascot-f/title_v2.webp"
OUT = ROOT / "tools/game-page/ui/mascot-live/title-v2"
SIZE = (720, 1440)

HAIR_TOP = 380     # skew origin of both hair layers (the page's transform-origin y = HAIR_TOP / 1440)
UNDERLAY = 30      # px of inpainted hair hidden under the body, wider than the widest sway
HAIR_L = [(0, HAIR_TOP), (225, HAIR_TOP), (225, 530), (190, 540), (185, 720), (240, 690), (295, 730),
          (295, 830), (250, 860), (0, 860)]
HAIR_R = [(500, HAIR_TOP), (720, HAIR_TOP), (720, 690), (600, 690), (560, 560), (530, 470), (500, 420)]
HAND_SEED = (270, 300)          # a palm pixel: the hand is the region the dark outline closes around it
WRIST_Y = 372                   # the hand layer stops here, hidden by the cuff
CUFF = (205, 345, 320, 425)     # box around the cuff: its pixels, minus the wrist in its opening, go on top
# each variant is taken from these ellipses only, feathered at the rim, so drift elsewhere in it is dropped
PATCHES = {
    "mouth": [(393, 212, 497, 293)],
    "eye": [(336, 146, 438, 236), (440, 136, 534, 230)],   # each eye on its own: the bangs between them stay
}
TONE_MATCHED = {"mouth"}   # parts whose area rim is plain skin (an eye's rim crosses hair, so its mean means nothing)
EDIT_BASE_SHOWS = {"mouth": "mouth_wide"}   # what the edit base itself has, as a variant name
REST = {"mouth": "mouth_small"}             # what the still and base show


def variants(part):
    return sorted(p.stem for p in SRC.glob(f"{part}_*.*"))


def load_rgb(name):
    path = next(SRC.glob(name + ".*"))
    return np.asarray(Image.open(path).convert("RGB").resize(SIZE, Image.LANCZOS)).astype(np.float32)


def hair_colour(rgb):
    hsv = cv2.cvtColor(rgb.astype(np.uint8), cv2.COLOR_RGB2HSV).astype(int)
    return (hsv[..., 0] >= 5) & (hsv[..., 0] <= 25) & (hsv[..., 1] > 60) & (rgb.mean(2) > 120)


def ringed_by(mask, lab, i, stats, width=5):
    """Share of the pixels just around component i that are in mask."""
    x, y, w, h = stats[i, :4]
    box = (slice(max(y - width, 0), y + h + width), slice(max(x - width, 0), x + w + width))
    comp = (lab[box] == i).astype(np.uint8)
    ring = (cv2.dilate(comp, np.ones((width,) * 2, np.uint8)) > 0) & (comp == 0)
    return mask[box][ring].mean()


def cut_out(rgb):
    """RGBA from art on white: the background is the near-white area joined to the canvas edge,
    plus the white gaps the long curls close off (white pockets in the hair masses, ringed by hair)."""
    lo, sat = rgb.min(2), rgb.max(2) - rgb.min(2)
    white = ((lo > 232) & (sat < 14)).astype(np.uint8)
    n, lab, stats, _ = cv2.connectedComponentsWithStats(white, connectivity=4)
    edge = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]]))) - {0}
    hair = cv2.dilate(hair_colour(rgb).astype(np.uint8), np.ones((5, 5), np.uint8)) > 0   # over the strand outline
    zone = poly_mask(HAIR_L) | poly_mask(HAIR_R)
    gaps = {i for i in range(1, n) if i not in edge and stats[i, cv2.CC_STAT_AREA] > 100
            and zone[lab == i].mean() > 0.5 and ringed_by(hair, lab, i, stats, 7) > 0.6}
    bg = np.isin(lab, list(edge | gaps))
    rim = cv2.dilate(bg.astype(np.uint8), np.ones((5, 5), np.uint8)).astype(bool) & ~bg
    alpha = np.where(bg, 0.0, 1.0)
    alpha[rim] = np.clip((255 - lo[rim]) / 60, 0, 1)   # anti-aliased edge pixels are a mix with white
    a = np.maximum(alpha, 1e-3)[..., None]
    colour = np.clip((rgb - 255 * (1 - a)) / a, 0, 255)  # take the white back out of them
    colour[bg] = 0                                       # nothing under the transparent area: smaller files
    return np.dstack([colour, alpha * 255]).round().astype(np.uint8)


def poly_mask(poly):
    m = Image.new("L", SIZE, 0)
    ImageDraw.Draw(m).polygon(poly, fill=255)
    return np.asarray(m) > 0


def hair_layer(src, poly):
    """Hair inside poly (by colour, so the arm, bag and skirt in front stay in base), plus a hidden underlay."""
    rgb, alpha = src[..., :3], src[..., 3]
    hair = hair_colour(rgb)
    # whatever is not hair-coloured, minus thin lines (outline, strands) and the hair's own highlights
    other = cv2.morphologyEx(((alpha > 0) & ~hair).astype(np.uint8), cv2.MORPH_OPEN, np.ones((5, 5), np.uint8))
    n, lab, stats, _ = cv2.connectedComponentsWithStats(other, connectivity=4)
    parts = []
    for i in range(1, n):
        area = stats[i, cv2.CC_STAT_AREA]
        if area < 60:
            continue
        if area > 1500:                                  # anything this big is a sleeve, the bag, the skirt...
            parts.append(i)
            continue
        if ringed_by(hair, lab, i, stats) < 0.5:        # a highlight is ringed by hair colour, a sleeve by its outline
            parts.append(i)
    front = cv2.dilate(np.isin(lab, parts).astype(np.uint8), np.ones((5, 5), np.uint8)) > 0   # with their outline
    inside = poly_mask(poly) & (alpha > 0) & ~front
    grown = cv2.dilate(inside.astype(np.uint8), np.ones((2 * UNDERLAY + 1,) * 2, np.uint8)) > 0
    band = grown & ~inside & (alpha > 200)
    band[:HAIR_TOP] = False
    keep = (band | ~(inside | band)).astype(np.uint8) * 255
    filled = cv2.inpaint(np.ascontiguousarray(rgb[..., ::-1]), keep, 7, cv2.INPAINT_TELEA)[..., ::-1]
    out = np.zeros_like(src)
    out[inside] = src[inside]
    out[band, :3] = filled[band]
    out[band, 3] = 255
    return out, inside


def hand_mask(src):
    """Palm and fingers: flood fill from the palm up to the dark outline, grown over the outline."""
    lum = src[..., :3].astype(int).mean(2)
    dark = cv2.dilate(((lum < 110) & (src[..., 3] > 0)).astype(np.uint8), np.ones((2, 2), np.uint8))
    fill = (1 - dark) * 255
    cv2.floodFill(fill, None, HAND_SEED, 128)
    inside = (fill == 128).astype(np.uint8)
    near = cv2.dilate(inside, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (11, 11))) > 0
    hand = near & (src[..., 3] > 0)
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


def feather(ellipses):
    m = Image.new("L", SIZE, 0)
    for box in ellipses:
        ImageDraw.Draw(m).ellipse(box, fill=255)
    return cv2.GaussianBlur(np.asarray(m, np.float32), (0, 0), 5) / 255


def part_mask(part):
    """The part's feathered area, minus where a part listed before it reaches: there that part's patch shows the
    whole overlap in every frame, so no patch carries a stale piece of another part (the wide mouth's art has open
    eyes, and so on) and no stale piece of the edit base is left showing between two patches."""
    parts = list(PATCHES)
    before = [feather(PATCHES[p]) for p in parts[:parts.index(part)]]
    return feather(PATCHES[part]) * (1 - np.maximum.reduce(before)) if before else feather(PATCHES[part])


def tone_matched(variant, under, mask):
    """The variant shifted by its mean colour difference to `under` along the soft rim of mask, so a redraw that
    came back a shade lighter or darker does not show as a patch."""
    rim = (mask > .05) & (mask < .95)
    return np.clip(variant + (under[rim] - variant[rim]).mean(0), 0, 255)


def patch(variant, src, part):
    """The variant inside the part's area, on the figure's own alpha."""
    if part in TONE_MATCHED:
        variant = tone_matched(variant, src[..., :3].astype(np.float32), part_mask(part))
    out = np.zeros_like(src)
    out[..., 3] = (part_mask(part) * src[..., 3]).round().astype(np.uint8)
    shown = out[..., 3] > 0
    out[shown, :3] = variant[shown].round().astype(np.uint8)
    return out


def save(arr, path, **kw):
    Image.fromarray(arr).save(path, method=6, exact=True, **({"quality": 90, "alpha_quality": 100} | kw))


def load_variant(name):
    return load_rgb("edit-base" if name in EDIT_BASE_SHOWS.values() else name)


def main():
    art = load_rgb("edit-base")
    for part, name in REST.items():
        m = part_mask(part)
        rest = load_rgb(name)
        if part in TONE_MATCHED:
            rest = tone_matched(rest, art, m)
        art = art * (1 - m[..., None]) + rest * m[..., None]
    src = cut_out(art)
    alpha = src[..., 3]
    save(src, STILL)
    OUT.mkdir(parents=True, exist_ok=True)
    save(shadow(alpha), OUT / "shadow.webp", quality=60, alpha_quality=60)
    base = src.copy()
    for name, poly in (("hair_l", HAIR_L), ("hair_r", HAIR_R)):
        layer, inside = hair_layer(src, poly)
        save(layer, OUT / f"{name}.webp")
        base[inside] = 0
    hand, wrist = hand_mask(src)
    cuff = np.zeros(hand.shape, bool)
    x0, y0, x1, y1 = CUFF
    cuff[y0:y1, x0:x1] = True
    cuff &= ~wrist & (alpha > 0)
    for name, mask in (("hand", hand), ("cuff", cuff)):
        layer = np.zeros_like(src)
        layer[mask] = src[mask]
        save(layer, OUT / f"{name}.webp")
    plate = cut_out(load_rgb("no_hand")) if any(SRC.glob("no_hand.*")) else behind(base, hand)
    base[hand] = plate[hand]
    save(base, OUT / "base.webp")
    for part in PATCHES:
        names = set(variants(part)) | ({EDIT_BASE_SHOWS[part]} if part in EDIT_BASE_SHOWS else set())
        for name in sorted(names - {REST.get(part)}):
            save(patch(load_variant(name), src, part), OUT / f"{name}.webp")
        for old in OUT.glob(f"{part}_*.webp"):   # the rest face, or a variant no longer at the source
            if old.stem not in names or old.stem == REST.get(part):
                old.unlink()
    # proof: the stack at rest against the still
    stack = Image.new("RGBA", SIZE)
    for name in ("hair_l", "hair_r", "base", "hand", "cuff"):
        stack.alpha_composite(Image.open(OUT / f"{name}.webp").convert("RGBA"))
    pre = lambda a: a[..., :3].astype(np.int16) * a[..., 3:].astype(np.int16) // 255
    diff = np.abs(pre(np.asarray(stack)) - pre(src))
    print("rest stack vs still: mean", round(float(diff.mean()), 3), "p99", float(np.percentile(diff, 99)))
    for f in [STILL, *sorted(OUT.glob("*.webp"))]:
        print(f.name, f.stat().st_size)


if __name__ == "__main__":
    main()
