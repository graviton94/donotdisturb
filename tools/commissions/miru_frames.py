"""Motion frames for Miru art from ChatGPT partial edits: only the part that changed is taken, the rest stays the base.

  python3 tools/commissions/miru_frames.py <base.png> <out_dir> <name>=<edit.png>@<x0>,<y0>,<x1>,<y1> ...

base.png   the still on the key colour (the delivery the app art was cut from), at app size
edit.png   a ChatGPT edit of that still with one part changed (eyes, mouth, hand); any size or framing
box        where the change may be, in base pixels; nothing outside it is taken from the edit

Each edit is registered to the base (SIFT + RANSAC similarity, then ECC inside the box). Inside the box only pixels
that really changed are taken, grown and feathered so the seam falls where both drawings agree. Cut-out and white rim
follow miru_cutout, so frame 0 (base) is pixel-equal to the app still and the other frames differ only in their box.
Writes <out_dir>/base.webp and <out_dir>/<name>.webp.
"""
import os
import sys
import cv2
import numpy as np
from PIL import Image
from scipy import ndimage

from miru_cutout import key_out, clean, rim

DIFF = 70      # summed RGB difference that counts as a real change (line jitter stays below after registration)
GROW = 14      # px the change mask grows past the change, so the seam sits on agreeing pixels
FEATHER = 6    # px of soft edge on the mask


def register(edit, base):
    """Similarity transform taking the edit onto the base, from SIFT matches over the whole figure."""
    sift = cv2.SIFT_create(8000)
    ke, de = sift.detectAndCompute(cv2.cvtColor(edit, cv2.COLOR_BGR2GRAY), None)
    kb, db = sift.detectAndCompute(cv2.cvtColor(base, cv2.COLOR_BGR2GRAY), None)
    good = [a for a, b in cv2.BFMatcher().knnMatch(de, db, k=2) if a.distance < 0.75 * b.distance]
    src = np.float32([ke[m.queryIdx].pt for m in good])
    dst = np.float32([kb[m.trainIdx].pt for m in good])
    M, _ = cv2.estimateAffinePartial2D(src, dst, ransacReprojThreshold=3, maxIters=5000)
    h, w = base.shape[:2]
    return cv2.warpAffine(edit, M, (w, h), flags=cv2.INTER_LANCZOS4, borderValue=(255, 0, 255))


def refine(edit, base, box):
    """Small local shift so the box itself lines up (faces and hands drift a pixel or two from the body)."""
    x0, y0, x1, y1 = box
    g = lambda im: cv2.GaussianBlur(cv2.cvtColor(im[y0:y1, x0:x1], cv2.COLOR_BGR2GRAY), (5, 5), 0).astype(np.float32)
    warp = np.eye(2, 3, dtype=np.float32)
    try:
        _, warp = cv2.findTransformECC(g(base), g(edit), warp, cv2.MOTION_TRANSLATION,
                                       (cv2.TERM_CRITERIA_EPS | cv2.TERM_CRITERIA_COUNT, 200, 1e-5), None, 5)
    except cv2.error:
        return edit
    h, w = base.shape[:2]
    return cv2.warpAffine(edit, warp, (w, h), flags=cv2.INTER_LANCZOS4 | cv2.WARP_INVERSE_MAP,
                          borderValue=(255, 0, 255))


def change_mask(edit, base, box):
    """Feathered 0..1 mask of real change inside the box."""
    d = np.abs(cv2.GaussianBlur(edit, (3, 3), 0).astype(int) - cv2.GaussianBlur(base, (3, 3), 0).astype(int)).sum(2)
    m = np.zeros(d.shape, bool)
    x0, y0, x1, y1 = box
    m[y0:y1, x0:x1] = d[y0:y1, x0:x1] > DIFF
    m = ndimage.binary_opening(m, iterations=1)                    # lone jitter pixels out
    lab, n = ndimage.label(m)
    if n:
        sizes = ndimage.sum(m, lab, range(1, n + 1))
        m = np.isin(lab, 1 + np.where(sizes >= 0.05 * sizes.max())[0])
    m = ndimage.binary_dilation(m, iterations=GROW)
    m = ndimage.binary_fill_holes(m)
    inner = np.zeros_like(m); inner[y0 + FEATHER:y1 - FEATHER, x0 + FEATHER:x1 - FEATHER] = True
    soft = ndimage.gaussian_filter((m & inner).astype(float), FEATHER / 2)
    return np.clip(soft, 0, 1)


def blend(base_rgba, edit_rgba, mask):
    """Premultiplied mix of two cut-outs, so background showing through the edit (a moved hand) stays clear."""
    b = base_rgba.astype(float) / 255; e = edit_rgba.astype(float) / 255
    m = mask[..., None]
    a = b[..., 3:] * (1 - m) + e[..., 3:] * m
    rgb = (b[..., :3] * b[..., 3:] * (1 - m) + e[..., :3] * e[..., 3:] * m) / np.maximum(a, 1e-6)
    return (np.dstack([rgb, a]) * 255).round().astype(np.uint8)


def frame(base_bgr, edit_path, box):
    edit = refine(register(cv2.imread(edit_path), base_bgr), base_bgr, box)
    mask = change_mask(edit, base_bgr, box)
    cut = lambda bgr: np.asarray(key_out(Image.fromarray(cv2.cvtColor(bgr, cv2.COLOR_BGR2RGB))))
    return rim(clean(Image.fromarray(blend(cut(base_bgr), cut(edit), mask))))


def save(img, path):
    img.save(path, quality=90, method=6)


if __name__ == "__main__":
    if len(sys.argv) < 4:
        raise SystemExit(__doc__)
    base_path, out = sys.argv[1:3]
    os.makedirs(out, exist_ok=True)
    base = cv2.imread(base_path)
    save(rim(clean(key_out(Image.open(base_path)))), os.path.join(out, "base.webp"))
    for spec in sys.argv[3:]:
        name, rest = spec.split("=", 1)
        path, box = rest.rsplit("@", 1)
        save(frame(base, path, tuple(int(v) for v in box.split(","))), os.path.join(out, name + ".webp"))
        print(name, "ok")
