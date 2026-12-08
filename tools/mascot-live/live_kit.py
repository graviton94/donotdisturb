"""Shared steps for cutting a live Miru from commissioned art (form B: one edit base on white plus same-canvas
variants that change one thing each). The build scripts (build_title_live.py, build_rig1_live.py) hold the
coordinates; everything here works on arrays of the output size, in that output's pixel coordinates.
"""
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw


def load_rgb(src: Path, name, size):
    path = next(src.glob(name + ".*"))
    return np.asarray(Image.open(path).convert("RGB").resize(size, Image.LANCZOS)).astype(np.float32)


def variants(src: Path, part):
    return sorted(p.stem for p in src.glob(f"{part}_*.*"))


def save(arr, path, **kw):
    Image.fromarray(arr).save(path, method=6, exact=True, **({"quality": 90, "alpha_quality": 100} | kw))


def poly_mask(poly, size):
    m = Image.new("L", size, 0)
    ImageDraw.Draw(m).polygon(poly, fill=255)
    return np.asarray(m) > 0


def feather(ellipses, size, sigma=5):
    m = Image.new("L", size, 0)
    for box in ellipses:
        ImageDraw.Draw(m).ellipse(box, fill=255)
    return cv2.GaussianBlur(np.asarray(m, np.float32), (0, 0), sigma) / 255


def part_masks(patches, size):
    """Each part's feathered area, minus where a part listed before it reaches: there that part's patch shows the
    whole overlap in every frame, so no patch carries a stale piece of another part (the wide mouth's art has open
    eyes, and so on) and no stale piece of the edit base is left showing between two patches."""
    out, taken = {}, np.zeros(size[::-1], np.float32)
    for part, ellipses in patches.items():
        own = feather(ellipses, size)
        out[part] = own * (1 - taken)
        taken = np.maximum(taken, own)
    return out


def hair_colour(rgb):
    hsv = cv2.cvtColor(rgb.astype(np.uint8), cv2.COLOR_RGB2HSV).astype(int)
    # hair runs hue 8-17, saturation 72-165 (5th-95th percentile); gold trims (clocks, buckles) sit at hue ~22 and
    # saturation ~250, so they stay out
    return (hsv[..., 0] >= 5) & (hsv[..., 0] <= 19) & (hsv[..., 1] > 60) & (hsv[..., 1] < 215) & (rgb.mean(2) > 120)


def ringed_by(mask, lab, i, stats, width=5):
    """Share of the pixels just around component i that are in mask."""
    x, y, w, h = stats[i, :4]
    box = (slice(max(y - width, 0), y + h + width), slice(max(x - width, 0), x + w + width))
    comp = (lab[box] == i).astype(np.uint8)
    ring = (cv2.dilate(comp, np.ones((width,) * 2, np.uint8)) > 0) & (comp == 0)
    return mask[box][ring].mean()


def drawn_inside(lab, i, stats):
    """Whether white component i has something drawn inside it (a clock face has its hands and marks): a gap
    between curls is plain background, so it has no holes."""
    x, y, w, h = stats[i, :4]
    comp = (lab[y:y + h, x:x + w] == i).astype(np.uint8)
    outside = np.pad(1 - comp, 1, constant_values=1)
    cv2.floodFill(outside, None, (0, 0), 0)   # what is left of the non-component pixels is enclosed by it
    return outside.sum() > 12


def cut_out(rgb, hair_zone):
    """RGBA from art on white: the background is the near-white area joined to the canvas edge, plus the white
    gaps the long curls close off (white pockets inside hair_zone, ringed by hair colour)."""
    lo, sat = rgb.min(2), rgb.max(2) - rgb.min(2)
    white = ((lo > 232) & (sat < 14)).astype(np.uint8)
    n, lab, stats, _ = cv2.connectedComponentsWithStats(white, connectivity=4)
    edge = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]]))) - {0}
    hair = cv2.dilate(hair_colour(rgb).astype(np.uint8), np.ones((5, 5), np.uint8)) > 0   # over the strand outline
    gaps = {i for i in range(1, n) if i not in edge and stats[i, cv2.CC_STAT_AREA] > 100
            and hair_zone[lab == i].mean() > 0.5 and ringed_by(hair, lab, i, stats, 7) > 0.6
            and not drawn_inside(lab, i, stats)}
    bg = np.isin(lab, list(edge | gaps))
    rim = cv2.dilate(bg.astype(np.uint8), np.ones((5, 5), np.uint8)).astype(bool) & ~bg
    alpha = np.where(bg, 0.0, 1.0)
    alpha[rim] = np.clip((255 - lo[rim]) / 60, 0, 1)   # anti-aliased edge pixels are a mix with white
    a = np.maximum(alpha, 1e-3)[..., None]
    colour = np.clip((rgb - 255 * (1 - a)) / a, 0, 255)  # take the white back out of them
    colour[bg] = 0                                       # nothing under the transparent area: smaller files
    return np.dstack([colour, alpha * 255]).round().astype(np.uint8)


def hair_layer(src, zone, hair_top, underlay, not_hair=None):
    """Hair inside zone (by colour, so an arm, bag or skirt in front stays in base), plus a hidden underlay of
    `underlay` px of mirrored hair under the body, wider than the widest sway. `not_hair` marks pixels that are
    never hair, however thin. Returns the layer and its own pixels."""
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
    front = np.isin(lab, parts) if not_hair is None else np.isin(lab, parts) | not_hair
    front = cv2.dilate(front.astype(np.uint8), np.ones((5, 5), np.uint8)) > 0   # with their outline
    inside = zone & (alpha > 0) & ~front
    grown = cv2.dilate(inside.astype(np.uint8), np.ones((2 * underlay + 1,) * 2, np.uint8)) > 0
    band = grown & ~inside & (alpha > 200)
    band[:hair_top] = False
    out = np.zeros_like(src)
    out[inside] = src[inside]
    out[band, :3] = mirrored(rgb, inside, band)
    out[band, 3] = 255
    return out, inside


def mirrored(rgb, inside, band, skip=2):
    """Colour for the band pixels: the hair mirrored across its nearest edge in the same row (past `skip` px of
    outline), so the strands, which run down, carry on where a sway uncovers the underlay instead of smearing."""
    out = np.zeros((int(band.sum()), 3), rgb.dtype)
    hair_rows = np.nonzero(inside.any(1))[0]
    k = 0
    for y in np.nonzero(band.any(1))[0]:
        band_x = np.nonzero(band[y])[0]
        y = hair_rows[np.abs(hair_rows - y).argmin()]   # a band row below the hair's end mirrors the last hair row
        hair_x = np.nonzero(inside[y])[0]
        i = np.clip(np.searchsorted(hair_x, band_x), 1, len(hair_x)) - 1
        j = np.minimum(i + 1, len(hair_x) - 1)
        edge = np.where(np.abs(hair_x[i] - band_x) <= np.abs(hair_x[j] - band_x), hair_x[i], hair_x[j])
        src_x = np.clip(2 * edge - band_x + np.sign(edge - band_x) * skip, 0, rgb.shape[1] - 1)
        src_x = np.where(inside[y, src_x], src_x, edge)   # a run thinner than the reach: the edge colour
        out[k:k + len(band_x)] = rgb[y, src_x]
        k += len(band_x)
    return out


def hand_mask(src, seed, wrist_y):
    """Palm and fingers: flood fill from a palm pixel up to the dark outline, grown over the outline, cut at the
    wrist (below wrist_y the cuff hides it). Returns the hand and the bare inside (the wrist in the cuff's opening)."""
    lum = src[..., :3].astype(int).mean(2)
    dark = cv2.dilate(((lum < 110) & (src[..., 3] > 0)).astype(np.uint8), np.ones((2, 2), np.uint8))
    fill = (1 - dark) * 255
    cv2.floodFill(fill, None, seed, 128)
    inside = (fill == 128).astype(np.uint8)
    near = cv2.dilate(inside, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (11, 11))) > 0
    hand = near & (src[..., 3] > 0)
    hand[wrist_y:] = False
    return hand, inside > 0


def cuff_mask(src, box, wrist):
    """The cuff's pixels inside box, minus the wrist in its opening: drawn over the hand so the wrist stays in."""
    cuff = np.zeros(wrist.shape, bool)
    x0, y0, x1, y1 = box
    cuff[y0:y1, x0:x1] = True
    return cuff & ~wrist & (src[..., 3] > 0)


def behind(src, mask):
    """What the figure would show under mask, colour and alpha inpainted from around it."""
    m = mask.astype(np.uint8) * 255
    rgb = cv2.inpaint(np.ascontiguousarray(src[..., 2::-1]), m, 9, cv2.INPAINT_TELEA)[..., ::-1]
    alpha = cv2.inpaint(np.ascontiguousarray(src[..., 3]), m, 9, cv2.INPAINT_TELEA)
    return np.dstack([rgb, alpha])


def shadow(alpha, dy=19, sigma=14, colour=(0x4a, 0x3a, 0x8a), opacity=0x30 / 255):
    """A drop shadow baked as a layer, so the page moves it instead of filtering every frame. The defaults are the
    title still's CSS drop-shadow(0 .3em .5em #4a3a8a30) at a 720-wide figure's scale."""
    a = cv2.GaussianBlur(np.roll(alpha, dy, axis=0).astype(np.float32), (0, 0), sigma) * opacity
    out = np.zeros(alpha.shape + (4,), np.uint8)
    out[..., :3] = colour
    out[..., 3] = np.clip(a, 0, 255)
    return out


def tone_matched(variant, under, mask):
    """The variant shifted by its mean colour difference to `under` along the soft rim of mask, so a redraw that
    came back a shade lighter or darker does not show as a patch."""
    rim = (mask > .05) & (mask < .95)
    return np.clip(variant + (under[rim] - variant[rim]).mean(0), 0, 255)


def patch(variant, src, mask, tone=False):
    """The variant inside mask (0..1), on the figure's own alpha."""
    if tone:
        variant = tone_matched(variant, src[..., :3].astype(np.float32), mask)
    out = np.zeros_like(src)
    out[..., 3] = (mask * src[..., 3]).round().astype(np.uint8)
    shown = out[..., 3] > 0
    out[shown, :3] = variant[shown].round().astype(np.uint8)
    return out


def layer(src, mask):
    """src's pixels under a hard mask, transparent elsewhere."""
    out = np.zeros_like(src)
    out[mask] = src[mask]
    return out


def aligned(variant, base, roi, ignore=None, motion=cv2.MOTION_EUCLIDEAN):
    """The variant moved onto base. AI redraws come back shifted (up to ~20 px at 720 wide) and a little turned,
    so a part cut from them would not sit on the base. The shift is found on roi (x0, y0, x1, y1), a region both
    share, with `ignore` (a mask of what the variant changes) left out; first by phase correlation, then refined
    by ECC as `motion`. Returns the moved variant and the (dx, dy) it was moved by."""
    x0, y0, x1, y1 = roi
    mask = np.zeros(base.shape[:2], np.uint8)
    mask[y0:y1, x0:x1] = 255
    if ignore is not None:
        mask[ignore] = 0
    return _aligned_on(variant, base, roi, mask, motion)


def aligned_around(variant, base, part_mask, width=61, ignore=None):
    """The variant moved onto base by the ring of `width` px around a face part only. A redrawn head is not the
    base's head moved as a whole (the chin or the cheeks shift on their own), so a part patch lines up best with
    what lies just around it; a shift, turn, scale and shear (affine) takes up the rest. `ignore` leaves out what
    the variant changes there. Returns as aligned()."""
    core = (part_mask > .02).astype(np.uint8)
    ring = (cv2.dilate(core, np.ones((width, width), np.uint8)) > 0) & (core == 0)
    if ignore is not None:
        ring &= ~ignore
    ys, xs = np.nonzero(ring)
    roi = (xs.min(), ys.min(), xs.max() + 1, ys.max() + 1)
    return _aligned_on(variant, base, roi, ring.astype(np.uint8) * 255, cv2.MOTION_AFFINE)


def _aligned_on(variant, base, roi, mask, motion):
    x0, y0, x1, y1 = roi
    gray = lambda a: cv2.cvtColor(a.astype(np.uint8), cv2.COLOR_RGB2GRAY).astype(np.float32)
    g_base, g_var = gray(base), gray(variant)
    win = cv2.createHanningWindow((x1 - x0, y1 - y0), cv2.CV_32F)
    (dx, dy), _ = cv2.phaseCorrelate(g_base[y0:y1, x0:x1], g_var[y0:y1, x0:x1], win)
    warp = np.array([[1, 0, dx], [0, 1, dy]], np.float32)
    criteria = (cv2.TERM_CRITERIA_EPS | cv2.TERM_CRITERIA_COUNT, 200, 1e-5)
    try:
        _, warp = cv2.findTransformECC(g_base, g_var, warp, motion, criteria, mask, 5)
    except cv2.error:
        pass   # phase correlation alone is close enough for a part patch
    h, w = g_base.shape
    moved = cv2.warpAffine(variant, warp, (w, h), flags=cv2.INTER_LINEAR | cv2.WARP_INVERSE_MAP,
                           borderMode=cv2.BORDER_REPLICATE)
    return moved, (float(warp[0, 2]), float(warp[1, 2]))


def proof(layers, src):
    """Mean and 99th percentile of |stack - src| on premultiplied colour: the stack at rest must be the still."""
    stack = Image.new("RGBA", src.shape[1::-1])
    for arr in layers:
        stack.alpha_composite(Image.fromarray(arr))
    pre = lambda a: a[..., :3].astype(np.int16) * a[..., 3:].astype(np.int16) // 255
    diff = np.abs(pre(np.asarray(stack)) - pre(src))
    return round(float(diff.mean()), 3), float(np.percentile(diff, 99))
