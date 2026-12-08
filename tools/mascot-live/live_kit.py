"""Shared steps for cutting a live Miru from commissioned art (form B: one edit base on white plus same-canvas
variants that change one thing each). The build scripts (build_title_live.py, build_rig1_live.py) hold the
coordinates; everything here works on arrays of the cut size, in its pixel coordinates, except Upscaled, which
renders what was planned at the cut size at k times that size.
"""
import json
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


def white(rgb):
    return (rgb.min(2) > 232) & (rgb.max(2) - rgb.min(2) < 14)


def background(rgb, hair_zone):
    """Where art on white is background: the near-white area joined to the canvas edge, the white gaps the long
    curls close off (white pockets inside hair_zone, ringed by hair colour, with nothing drawn inside), and any
    pocket of flat paper white (between the legs, under a raised arm). Paper white is flat (std ~1.8 about ~254);
    whatever is drawn white, a sock, a cuff, a highlight, is shaded (std 3.5 and up about 245-251)."""
    n, lab, stats, _ = cv2.connectedComponentsWithStats(white(rgb).astype(np.uint8), connectivity=4)
    edge = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]]))) - {0}
    hair = cv2.dilate(hair_colour(rgb).astype(np.uint8), np.ones((5, 5), np.uint8)) > 0   # over the strand outline
    gaps = {i for i in range(1, n) if i not in edge and stats[i, cv2.CC_STAT_AREA] > 100
            and hair_zone[lab == i].mean() > 0.5 and ringed_by(hair, lab, i, stats, 7) > 0.6
            and not drawn_inside(lab, i, stats)}
    flat = {i for i in range(1, n) if i not in edge and stats[i, cv2.CC_STAT_AREA] > 30
            and is_paper(rgb[lab == i])}
    bg = np.isin(lab, list(edge | gaps | flat))
    return bg | residue(rgb, bg, 3)


def is_paper(px):
    return px.mean() > 252 and px.std() < 3


def on_white(rgb, bg, rim=5):
    """RGBA from art on white with background bg. The pixels within `rim` px of it are anti-aliased, a mix with
    white, up to the outline: past it, a near-white hair highlight is the art's own colour, not a see-through edge."""
    lo = rgb.min(2)
    line = rgb.mean(2) < 120
    edge = bg.astype(np.uint8)
    for _ in range(rim // 2):
        edge = cv2.dilate(edge, np.ones((3, 3), np.uint8)) & ~line
    edge = (cv2.dilate(edge, np.ones((3, 3), np.uint8)) > 0) & ~bg   # with the outline's own soft side
    alpha = np.where(bg, 0.0, 1.0)
    alpha[edge] = np.clip((255 - lo[edge]) / 60, 0, 1)
    a = np.maximum(alpha, 1e-3)[..., None]
    colour = np.clip((rgb - 255 * (1 - a)) / a, 0, 255)  # take the white back out of them
    colour[bg] = 0                                       # nothing under the transparent area: smaller files
    return np.dstack([colour, alpha * 255]).round().astype(np.uint8)


def residue(rgb, bg, reach):
    """Off-white pixels joined to the background within `reach` px without crossing a drawn line: the paper's
    shading and noise along an edge (around a curl gap), which reads as a pale halo on a dark page."""
    pale = (rgb.min(2) > 215) & (rgb.max(2) - rgb.min(2) < 20)
    grown = bg.astype(np.uint8)
    for _ in range(reach):
        grown = (cv2.dilate(grown, np.ones((3, 3), np.uint8)) & pale) | grown
    return (grown > 0) & ~bg


def cut_out(rgb, hair_zone):
    return on_white(rgb, background(rgb, hair_zone))


def hair_layer(src, zone, hair_top, underlay, not_hair=None):
    """Hair inside zone, with its hidden underlay (see hair_masks). Returns the layer and its own pixels."""
    inside, band = hair_masks(src, zone, hair_top, underlay, not_hair)
    return hair_fill(src, inside, band), inside


def hair_masks(src, zone, hair_top, underlay, not_hair=None, hair=None):
    """The hair's own pixels inside zone (by colour, so an arm, bag or skirt in front stays in base), and a band of
    `underlay` px under the body around them, wider than the widest sway, for a hidden underlay. `not_hair` marks
    pixels that are never hair, however thin; `hair` pixels that are, whatever their colour."""
    alpha = src[..., 3]
    coloured = hair_colour(src[..., :3])
    # whatever is not hair-coloured, minus thin lines (outline, strands) and the hair's own highlights
    other = cv2.morphologyEx(((alpha > 0) & ~coloured).astype(np.uint8), cv2.MORPH_OPEN, np.ones((5, 5), np.uint8))
    n, lab, stats, _ = cv2.connectedComponentsWithStats(other, connectivity=4)
    parts = []
    for i in range(1, n):
        area = stats[i, cv2.CC_STAT_AREA]
        if area < 60:
            continue
        if area > 1500:                                  # anything this big is a sleeve, the bag, the skirt...
            parts.append(i)
            continue
        if ringed_by(coloured, lab, i, stats) < 0.5:    # a highlight is ringed by hair colour, a sleeve by its outline
            parts.append(i)
    front = np.isin(lab, parts) | enclosed(lab, parts, stats)
    if not_hair is not None:
        front |= not_hair
    front = cv2.dilate(front.astype(np.uint8), np.ones((5, 5), np.uint8)) > 0   # with their outline
    inside = zone & (alpha > 0) & ~front
    if hair is not None:
        inside |= zone & (alpha > 0) & hair
    grown = cv2.dilate(inside.astype(np.uint8), np.ones((2 * underlay + 1,) * 2, np.uint8)) > 0
    band = grown & ~inside & (alpha > 200)
    band[:hair_top] = False
    return inside, band


def enclosed(lab, parts, stats, most=1500):
    """Pockets of up to `most` px that a single part closes all round: hair-coloured shading on a sleeve is the
    sleeve's (hair seen past an arm is closed off by the arm and the body together, and is bigger)."""
    out = np.zeros(lab.shape, bool)
    for i in parts:
        x, y, w, h = stats[i, :4]
        comp = (lab[y:y + h, x:x + w] == i).astype(np.uint8)
        outside = np.pad(1 - comp, 1, constant_values=1)
        cv2.floodFill(outside, None, (0, 0), 0)
        n, holes, hs, _ = cv2.connectedComponentsWithStats(outside[1:-1, 1:-1], connectivity=4)
        small = [j for j in range(1, n) if hs[j, cv2.CC_STAT_AREA] <= most]
        out[y:y + h, x:x + w] |= np.isin(holes, small)
    return out


def hair_fill(src, inside, band):
    """The hair layer: src's pixels inside, mirrored hair over the band, softened a little there (only a sliver of
    it ever shows, at the end of a sway, where mirrored strand lines would read as scratches)."""
    out = np.zeros_like(src)
    out[inside] = src[inside]
    out[band, :3] = mirrored(src[..., :3], inside & (src[..., 3] > 0), band)   # from drawn hair only
    out[band, :3] = cv2.GaussianBlur(out[..., :3], (0, 0), 2)[band]
    out[band, 3] = 255
    return out


def mirrored(rgb, inside, band, skip=4):
    """Colour for the band pixels: the hair mirrored across its nearest point (past `skip` px of outline), so the
    strands carry on where a sway uncovers the underlay, along any edge (a row-by-row mirror smears where the edge
    runs level, as under a bag)."""
    _, labels = cv2.distanceTransformWithLabels((~inside).astype(np.uint8), cv2.DIST_L2, 5,
                                                labelType=cv2.DIST_LABEL_PIXEL)
    hy, hx = np.nonzero(inside)
    at = np.zeros((labels.max() + 1, 2), np.float32)   # each label is one hair pixel: where it is
    at[labels[hy, hx]] = np.stack([hy, hx], 1)
    py, px = np.nonzero(band)
    q = at[labels[py, px]]                               # the nearest hair pixel to each band pixel
    d = q - np.stack([py, px], 1)
    unit = d / np.maximum(np.linalg.norm(d, axis=1, keepdims=True), 1e-6)
    s = np.round(q + d + unit * skip).astype(int)
    h, w = inside.shape
    s[:, 0], s[:, 1] = s[:, 0].clip(0, h - 1), s[:, 1].clip(0, w - 1)
    ok = inside[s[:, 0], s[:, 1]]                        # a run thinner than the reach: the edge colour
    q = q.astype(int)
    return np.where(ok[:, None], rgb[s[:, 0], s[:, 1]], rgb[q[:, 0], q[:, 1]])


def outlined(src, seed, grow=11, clip=True):
    """The region the dark outline closes around seed, grown over the outline (and kept to the figure, if clip).
    Returns it and the bare inside."""
    lum = src[..., :3].astype(int).mean(2)
    dark = cv2.dilate(((lum < 110) & (src[..., 3] > 0)).astype(np.uint8), np.ones((2, 2), np.uint8))
    fill = (1 - dark) * 255
    cv2.floodFill(fill, None, seed, 128)
    inside = (fill == 128).astype(np.uint8)
    near = cv2.dilate(inside, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (grow, grow))) > 0
    return (near & (src[..., 3] > 0) if clip else near), inside > 0


def hand_mask(src, seed, wrist_y, grow=11):
    """Palm and fingers of a raised hand with their outline, and below wrist_y only the bare wrist in the cuff's
    opening (the cuff, laid over it, hides its edge however the hand turns). Returns the hand and that bare inside.
    The outline is taken up to `grow` px out but only as far as it is line (darker than the hair, or soft), plus a
    px of rim: short of it a ghost of the line stays behind when the hand turns, past it the hand carries a halo of
    the hair beside it."""
    reach, inside = outlined(src, seed, grow, clip=False)
    line = reach & ((src[..., :3].astype(int).mean(2) < 200) | (src[..., 3] < 255))
    n, lab = cv2.connectedComponents(line.astype(np.uint8), connectivity=8)
    hand = np.isin(lab, np.unique(lab[inside])) & (lab > 0) | inside
    hand = cv2.dilate(hand.astype(np.uint8), np.ones((3, 3), np.uint8)) > 0
    hand[wrist_y:] &= inside[wrist_y:]
    return hand, inside


def cuff_mask(src, box, wrist):
    """The cuff's pixels inside box, minus the wrist in its opening: drawn over the hand so the wrist stays in."""
    cuff = np.zeros(wrist.shape, bool)
    x0, y0, x1, y1 = box
    cuff[y0:y1, x0:x1] = True
    return cuff & ~wrist & (src[..., 3] > 0)


def line_rim(cut, width, paper=200, ink=60):
    """A cut-out part whose outer `width` px are its outline's soft rim, as line only: each rim pixel becomes the
    outline's ink at the share of ink it holds (by how dark it is between `paper` and `ink`), so what the art had
    beside the line (hair, a white gap) does not ride along as a halo when the part moves."""
    alpha = cut[..., 3] > 0
    dist = cv2.distanceTransform(alpha.astype(np.uint8), cv2.DIST_L2, 5)
    rim = alpha & (dist <= width)
    lum = cut[..., :3].astype(np.float32).mean(2)
    line = alpha & (lum < ink + 20)
    colour = np.median(cut[line, :3], axis=0) if line.any() else np.zeros(3)
    out = cut.copy()
    out[rim, :3] = colour.astype(np.uint8)
    out[rim, 3] = (np.clip((paper - lum[rim]) / (paper - ink), 0, 1) * cut[rim, 3]).round().astype(np.uint8)
    return out


def cuff_front(part, rim, opening, grow=5):
    """The front of a sleeve's cuff in a part drawn with its opening empty: the band its outline closes around the
    rim pixel (with the cells on it), minus the opening around the opening pixel and the back rim beyond it, so a
    wrist set into the opening shows above the front and in front of the back."""
    band = outlined(part, rim, grow)[0].astype(np.uint8)
    outside = np.pad(1 - band, 1, constant_values=1)
    cv2.floodFill(outside, None, (0, 0), 0)
    band = (band | outside[1:-1, 1:-1]) > 0                      # with the cells it closes round
    hole = outlined(part, opening, 1)[1]
    ys, xs = np.nonzero(hole)
    back = np.zeros_like(band)
    for x in np.unique(xs):                                       # above the opening's middle, column by column
        col = ys[xs == x]
        back[:(col.min() + col.max()) // 2, x] = True
    return band & ~hole & ~back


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


def faded_out(mask, width, onto):
    """1 on mask, falling to 0 over `width` px beyond it where `onto` (what it may fade over), 0 elsewhere."""
    dist = cv2.distanceTransform((~mask).astype(np.uint8), cv2.DIST_L2, 5)
    ramp = np.clip(1 - dist / (width + 1), 0, 1) * onto
    return np.where(mask, 1, ramp).astype(np.float32)


def weighted(src, weight):
    """src with its alpha scaled by weight (0..1)."""
    out = src.copy()
    out[..., 3] = (src[..., 3] * weight).round().astype(np.uint8)
    out[out[..., 3] == 0] = 0
    return out


def detached(alpha, most):
    """Bits of up to `most` px that touch nothing else of the figure."""
    n, lab, stats, _ = cv2.connectedComponentsWithStats((alpha > 0).astype(np.uint8), connectivity=8)
    if n < 2:
        return np.zeros(alpha.shape, bool)
    main = stats[1:, cv2.CC_STAT_AREA].argmax() + 1
    return np.isin(lab, [i for i in range(1, n) if i != main and stats[i, cv2.CC_STAT_AREA] <= most])


def stacked(layers):
    out = Image.new("RGBA", layers[0].shape[1::-1])
    for arr in layers:
        out.alpha_composite(Image.fromarray(arr))
    return np.asarray(out)


def layer(src, mask):
    """src's pixels under a hard mask, transparent elsewhere."""
    out = np.zeros_like(src)
    out[mask] = src[mask]
    return out


def aligned(variant, base, roi, ignore=None, motion=cv2.MOTION_EUCLIDEAN):
    """The variant moved onto base. AI redraws come back shifted (up to ~20 px at 720 wide) and a little turned,
    so a part cut from them would not sit on the base. The shift is found on roi (x0, y0, x1, y1), a region both
    share, with `ignore` (a mask of what the variant changes) left out; first by phase correlation, then refined
    by ECC as `motion`. Returns the moved variant and the warp (2x3, for WARP_INVERSE_MAP) it was moved by."""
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
    return moved, warp


def keyed(rgb):
    """A part drawn on key green (#00FF00), as RGBA: alpha by the distance from that green, not by green over red
    and blue, so a green cuff cell (#34C759, 117 away) stays solid; the green spill taken off the soft fringe."""
    rgb = rgb.astype(np.float32)
    a = np.clip((np.linalg.norm(rgb - (0, 255, 0), axis=2) - 40) / 50, 0, 1)
    out = rgb.copy()
    # the spill: the soft fringe, and the line's own rim, which the key green tints (a dark line on green is dark
    # green, solid by its distance); a green cell well inside the drawing keeps its colour
    fringe = cv2.dilate((a < 1).astype(np.uint8), np.ones((5, 5), np.uint8)) > 0
    out[..., 1] = np.where(fringe, np.minimum(rgb[..., 1], rgb[..., [0, 2]].max(2) + 20), rgb[..., 1])
    return np.dstack([out, a * 255])


def plate(src: Path, name, size):
    """parts/<name> keyed, at size (RGBA, float). A plate is only shown where the edit base hides it (the hair
    behind the body, what is behind a raised hand), never instead of a drawn line of the base."""
    path = next((src / "parts").glob(name + ".*"))
    keyed_ = keyed(np.asarray(Image.open(path).convert("RGB")))
    return cv2.resize(keyed_, size, interpolation=cv2.INTER_AREA)


def warped(arr, warp, k=1):
    """arr moved by a warp (2x3, for WARP_INVERSE_MAP) found at 1/k of its size."""
    warp = np.float32(warp).copy()
    warp[:, 2] *= k
    return cv2.warpAffine(arr, warp, arr.shape[1::-1], flags=cv2.INTER_CUBIC | cv2.WARP_INVERSE_MAP).clip(0, 255)


def ring(mask, width):
    """The band of `width` px around mask, outside it."""
    m = mask.astype(np.uint8)
    return (cv2.dilate(m, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * width + 1,) * 2)) > 0) & ~mask


def plate_warp(part, art, use):
    """The warp (2x3, for WARP_INVERSE_MAP) that lays a plate on art. A part sheet is a redraw of the same canvas
    and lands within a few px, a little scaled; it is matched as an affine on blurred grey where the plate is solid
    and `use` (what both show) holds."""
    gray = lambda a: cv2.GaussianBlur(cv2.cvtColor(a[..., :3].clip(0, 255).astype(np.uint8), cv2.COLOR_RGB2GRAY),
                                      (0, 0), 1).astype(np.float32)
    mask = cv2.erode(((part[..., 3] > 250) & use).astype(np.uint8), np.ones((9, 9), np.uint8))
    warp = np.eye(2, 3, dtype=np.float32)
    criteria = (cv2.TERM_CRITERIA_EPS | cv2.TERM_CRITERIA_COUNT, 200, 1e-6)
    _, warp = cv2.findTransformECC(gray(art), gray(part), warp, cv2.MOTION_AFFINE, criteria, mask, 3)
    return warp


def proof(layers, src):
    """Mean and 99th percentile of |stack - src| on premultiplied colour: the stack at rest must be the still."""
    pre = lambda a: a[..., :3].astype(np.int16) * a[..., 3:].astype(np.int16) // 255
    diff = np.abs(pre(stacked(layers)) - pre(src))
    return round(float(diff.mean()), 3), float(np.percentile(diff, 99))


class Upscaled:
    """The sources at k times the cut size, to render what a build planned (and inspection checked) at the cut size.

    Each source is a Lanczos resize, with its Real-ESRGAN x2 crop (<src>/x2, see upscale_sources.py) laid over it,
    feathered at the crop's sides, where there is one. Planned masks are scaled up (a hard mask at half coverage),
    warps found at the cut size scale with their shift, and the background is decided again at the edge only, so
    the cut follows the sharper line."""

    def __init__(self, src: Path, size, k, feather=16):
        self.src, self.size, self.k, self.feather = src, size, k, feather
        self.big = (round(size[0] * k), round(size[1] * k))
        boxes = src / "x2" / "boxes.json"
        self.boxes = json.loads(boxes.read_text()) if boxes.exists() else {}

    def rgb(self, name, warp=None):
        path = next(self.src.glob(name + ".*"))
        im = Image.open(path).convert("RGB")
        out = np.asarray(im.resize(self.big, Image.LANCZOS)).astype(np.float32)
        x2 = self.src / "x2" / f"{name}.webp"
        if name in self.boxes and x2.exists():
            s = self.big[0] / im.width
            x0, y0, x1, y1 = [round(v * s) for v in self.boxes[name] or (0, 0, im.width, im.height)]
            piece = np.asarray(Image.open(x2).convert("RGB").resize((x1 - x0, y1 - y0), Image.LANCZOS), np.float32)
            w = self._weight(x0, y0, x1, y1)[..., None]
            out[y0:y1, x0:x1] = out[y0:y1, x0:x1] * (1 - w) + piece * w
        if warp is not None:
            warp = np.float32(warp).copy()
            warp[:, 2] *= self.k
            out = cv2.warpAffine(out, warp, self.big, flags=cv2.INTER_CUBIC | cv2.WARP_INVERSE_MAP,
                                 borderMode=cv2.BORDER_REPLICATE)
        return np.clip(out, 0, 255)

    def _weight(self, x0, y0, x1, y1):
        """1 inside the crop, ramping to 0 over `feather` px at each side that is not the canvas edge."""
        def ramp(n, lo_edge, hi_edge):
            r = np.ones(n, np.float32)
            f = np.linspace(0, 1, self.feather + 2)[1:-1]
            if not lo_edge:
                r[:self.feather] = f
            if not hi_edge:
                r[-self.feather:] = np.minimum(r[-self.feather:], f[::-1])
            return r
        return ramp(y1 - y0, y0 == 0, y1 == self.big[1])[:, None] * ramp(x1 - x0, x0 == 0, x1 == self.big[0])[None]

    def plate(self, name, warp):
        """plate() at this size, laid on the base by a warp found at the cut size."""
        return warped(plate(self.src, name, self.big), warp, self.k)

    def outside(self, name, mask):
        """Pixels of mask (cut size) that the x2 crop of name does not reach, feather included: they render from
        the Lanczos resize. 0 when the crop covers them, or when name has no crop yet."""
        if name not in self.boxes or self.boxes[name] is None:
            return 0
        w = Image.open(next(self.src.glob(name + ".*"))).width
        s, m = self.size[0] / w, self.feather / self.k
        x0, y0, x1, y1 = self.boxes[name]
        keep = mask.copy()
        keep[max(round(y0 * s + m), 0):round(y1 * s - m), max(round(x0 * s + m), 0):round(x1 * s - m)] = False
        return int(keep.sum())

    def soft(self, m):
        return cv2.resize(np.float32(m), self.big, interpolation=cv2.INTER_LINEAR)

    def mask(self, m):
        return self.soft(m) > .5

    def poly(self, poly):
        return poly_mask([(x * self.k, y * self.k) for x, y in poly], self.big)

    def cut(self, rgb, bg):
        """on_white at this size, with the background planned at the cut size: inside it and away from its edge
        stays background; along its edge, a pixel is background where it is white at this size and joined to that
        inside through white (a near-white hair highlight just past the outline is not)."""
        soft = self.soft(bg)
        core = soft > .99
        _, lab = cv2.connectedComponents((core | ((soft > .01) & white(rgb))).astype(np.uint8), connectivity=4)
        return on_white(rgb, np.isin(lab, np.unique(lab[core])), rim=round(5 * self.k) | 1)
