"""Build the title Miru still and its live layers from the commissioned part sheet.

Source: docs/design/mascot/live/title-v3/, all on one 887x1774 canvas:
  edit-base.png        the whole figure on white: where the waving hand and the face variants come from
  parts/hair_back.png  the back hair alone, on key green
  parts/body.png       the figure without the back hair and without the waving hand (the sleeve's opening drawn)
  parts/hand_wave.png  the waving hand alone, its wrist running on into the sleeve
  parts/cuff_front.png the front of that sleeve's cuff alone, laid over the wrist
  mouth_*, eye_*       face variants of the edit base
The layers are the parts as drawn, back to front, as a rig is built; nothing is cut out of a flat picture by colour
and nothing hidden is made up:
  ui/mascot-live/title-v2/   (the page loads these names)
    shadow      the still's drop shadow, baked (cut size)
    hair_l/r    the back hair below HAIR_TOP, split at HAIR_SPLIT, swayed by the page about HAIR_TOP
    base        the back hair above HAIR_TOP (it does not sway there), under the body; the rest mouth laid in
    mouth_*     patches over base, only around the mouth; eye_* around each eye
    hand        the hand part, turned by the page about the wrist
    cuff        the cuff_front part, over the wrist: the join of hand and sleeve is always under it
  ui/mascot-f/title_v2.webp  the still: the layers at rest
The parts are redrawn sheets, so each is laid on the edit base first (an affine, a few px; the cuff by a shift). The face variants are
laid on the edit base (where the body is laid too) by the ring around each part.

Run: python3 tools/mascot-live/build_title_live.py   (Pillow, numpy, opencv-python-headless)
Then python3 tools/game-page/build.py. Coordinates below are in the 720x1440 cut.
"""
from pathlib import Path

import cv2
import numpy as np

import live_kit as kit

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "docs/design/mascot/live/title-v3"
STILL = ROOT / "tools/game-page/ui/mascot-f/title_v2.webp"
OUT = ROOT / "tools/game-page/ui/mascot-live/title-v2"
SIZE = (720, 1440)
SCALE = 1.5          # output px per cut px

HAIR_TOP = 380       # the sway's origin row (the page's transform-origin y = HAIR_TOP / 1440)
HAIR_SPLIT = 390     # hair_l left of it, hair_r right: the column the body covers from the head down
SEAM = 3             # render px of hair in both base and the swaying layers, just above HAIR_TOP
WRIST_Y = 372        # the hand part is laid on the edit base's hand above this row (below it, it runs on into the
                     # sleeve, where the edit base has the cuff)
PATCHES = {
    "mouth": [(393, 212, 497, 293)],
    "eye": [(336, 146, 438, 236), (440, 136, 534, 230)],   # each eye on its own: the bangs between them stay
}
TONE_MATCHED = {"mouth"}                    # parts whose rim is plain skin
EDIT_BASE_SHOWS = {"mouth": "mouth_wide"}   # what the edit base itself has, as a variant name
REST = {"mouth": "mouth_small"}             # what the still and base show
PARTS = ("hair_back", "body", "hand_wave", "cuff_front")   # back to front, in parts/


def source(name):
    return "edit-base" if name in EDIT_BASE_SHOWS.values() else name


def plan():
    """Every decision, at the cut size: where each part sheet lies on the edit base, and how each face variant lies
    on the body. This is what inspect_live.py checks."""
    art = kit.load_rgb(SRC, "edit-base", SIZE)
    own = kit.on_white(art, kit.background(art, np.zeros(SIZE[::-1], bool)))[..., 3] > 0
    parts = {name: kit.plate(SRC, name, SIZE) for name in PARTS}
    above_wrist = np.zeros(SIZE[::-1], bool)
    above_wrist[:WRIST_Y] = True
    hand = (parts["hand_wave"][..., 3] > 127) & above_wrist
    warps = {"hand_wave": kit.plate_warp(parts["hand_wave"], art, above_wrist),
             "cuff_front": kit.plate_warp(parts["cuff_front"], art, own, cv2.MOTION_TRANSLATION)}
    near_hand = kit.ring(hand, 20) | hand
    warps["body"] = kit.plate_warp(parts["body"], art, own & ~near_hand)
    body = kit.warped(parts["body"], warps["body"]).round().astype(np.uint8)
    # the back hair, by the hair the edit base shows past the body
    warps["hair_back"] = kit.plate_warp(parts["hair_back"], art, own & (body[..., 3] == 0) & ~near_hand)
    for name, warp in warps.items():
        print(f"{name}: moved {warp[0, 2]:+.1f}, {warp[1, 2]:+.1f}, scale {warp[0, 0]:.3f}, {warp[1, 1]:.3f}")
    faces, masks = {}, kit.part_masks(PATCHES, SIZE)
    for part in PATCHES:
        for name in variants(part):
            faces[name] = (part, kit.aligned_around(kit.load_rgb(SRC, source(name), SIZE), art, masks[part])[1])
    return dict(warps=warps, faces=faces, masks=masks)


def variants(part):
    return sorted(set(kit.variants(SRC, part)) | ({EDIT_BASE_SHOWS[part]} if part in EDIT_BASE_SHOWS else set()))


def render(p, up):
    """The planned layers, in pixels at the render size (up: kit.Upscaled)."""
    layers = {}
    hair_back, body, hand, cuff = (up.plate(name, p["warps"][name]).round().astype(np.uint8) for name in PARTS)
    top, split = round(HAIR_TOP * up.k), round(HAIR_SPLIT * up.k)
    swaying = np.zeros(hair_back.shape[:2], bool)
    swaying[top - SEAM:] = True     # a few rows drawn in both, where the sway is still nil: no seam opens
    left = np.zeros_like(swaying)
    left[:, :split] = True
    layers["hair_l"] = kit.layer(hair_back, swaying & left)
    layers["hair_r"] = kit.layer(hair_back, swaying & ~left)
    still_hair = np.zeros_like(swaying)
    still_hair[:top] = True
    base = kit.stacked([kit.layer(hair_back, still_hair), body])
    masks = {part: up.soft(m) for part, m in p["masks"].items()}
    patches = {name: kit.patch(up.rgb(source(name), warp), base, masks[part], part in TONE_MATCHED)
               for name, (part, warp) in p["faces"].items()}
    for part, name in REST.items():
        base = kit.stacked([base, patches.pop(name)])
    layers["base"] = base
    layers.update(patches)
    layers["hand"], layers["cuff"] = hand, cuff
    still = kit.stacked([layers[n] for n in ("hair_l", "hair_r", "base", "hand", "cuff")])
    return still, layers


def main():
    p = plan()
    up = kit.Upscaled(SRC, SIZE, SCALE)
    still, layers = render(p, up)
    OUT.mkdir(parents=True, exist_ok=True)
    for old in OUT.glob("*.webp"):   # a variant no longer at the source
        if old.stem not in layers and old.stem != "shadow":
            old.unlink()
    kit.save(still, STILL)
    small = cv2.resize(still[..., 3], SIZE, interpolation=cv2.INTER_AREA)   # a blur: kept at the cut size
    kit.save(kit.shadow(small), OUT / "shadow.webp", quality=60, alpha_quality=60)
    for name, arr in layers.items():
        kit.save(arr, OUT / f"{name}.webp")
    for f in [STILL, *sorted(OUT.glob("*.webp"))]:
        print(f.name, f.stat().st_size)


if __name__ == "__main__":
    main()
