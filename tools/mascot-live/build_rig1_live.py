"""Build the dialogue Miru (rig v1) still and its live layers from the commissioned art.

Source: docs/design/mascot/live/rig1/ (form B: edit-base.png on white, 887x1774, and same-canvas variants that
change one thing each: eye_*, mouth_*, brow_*, arm_wave, arm_phone, arm_wave_no_hand).

The art is cut at 720x1440 and the output cropped to the dialogue's calf framing, 720x1152 like the F cuts, the
bottom faded out. All layers share that box, so the stack at rest equals the still:
  ui/mascot-f/rig1.webp     the still (shown first, and for reduce-motion or a failed load)
  ui/mascot-live/rig1/
    shadow                  baked drop shadow, the look of the dialogue's CSS drop-shadow
    hair_l, hair_r          long hair masses with an inpainted underlay, swayed by the page
    base                    the figure without the hair masses and without either arm's area
    arm_r_down, arm_r_wave  her right arm's area (viewer's left) hanging, or raised to wave; behind the waving
                            hand it shows the no-hand plate
    hand, cuff              the waving hand, turned about the wrist, and its cuff drawn over the wrist
    arm_l_down, arm_l_phone her left arm's area (viewer's right) hanging, or holding the phone
    mouth_*, eye_*, brow_*  patches over base; the edit base's own closed smile and open eyes are the rest face
Each arm area is where its pose differs from the edit base (inside the arm's zone), so both poses fill it fully
and the edge runs through pixels the two share. Variants come back shifted, so each is aligned first:
arm poses on the skirt and legs, face parts on the ring of skin and hair just around each part.

Run: python3 tools/mascot-live/build_rig1_live.py   (Pillow, numpy, opencv-python-headless)
Then python3 tools/game-page/build.py. Coordinates below are in the uncropped 720x1440 cut.
"""
from pathlib import Path

import cv2
import numpy as np

import live_kit as kit

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "docs/design/mascot/live/rig1"
STILL = ROOT / "tools/game-page/ui/mascot-f/rig1.webp"
OUT = ROOT / "tools/game-page/ui/mascot-live/rig1"
SIZE = (720, 1440)
CROP = (20, 1172)    # rows kept: from above the buns to mid-calf, the F cuts' 720x1152 box
FADE = 90            # px at the bottom faded to transparent, as the F cuts are

HAIR_TOP = 330
UNDERLAY = 30
HAIR_L = [(30, HAIR_TOP), (300, HAIR_TOP), (300, 560), (250, 700), (270, 820), (30, 820)]
HAIR_R = [(500, HAIR_TOP), (650, HAIR_TOP), (650, 660), (570, 660), (545, 520), (505, 430)]

BODY_ROI = (200, 880, 600, 1400)   # what arm variants are aligned on: skirt, legs and shoes
PATCHES = {   # mouth first: where areas overlap, the earlier part's patch shows the overlap
    "mouth": [(398, 216, 462, 274)],   # inside the skin: under the nose, above the chin line
    "eye": [(316, 158, 404, 234), (423, 136, 497, 214)],
    "brow": [(322, 118, 406, 172), (410, 96, 496, 150)],
}
TONE_MATCHED = {"mouth"}
ARMS = {   # side: zone the pose may change, pose variant
    "arm_r": ([(30, 150), (260, 150), (270, 330), (330, 380), (330, 880), (30, 880)], "arm_wave"),
    "arm_l": ([(480, 280), (720, 280), (720, 880), (480, 880)], "arm_phone"),
}
WAVE_NO_HAND = "arm_wave_no_hand"
HAND_SEED = (168, 274)          # a palm pixel of the waving hand
WRIST_Y = 322                   # the hand layer stops here, hidden by the cuff
CUFF = (138, 304, 216, 374)


def load(name):
    return kit.load_rgb(SRC, name, SIZE)


def aligned(name, base, roi, ignore=None):
    moved, (dx, dy) = kit.aligned(load(name), base, roi, ignore)
    print(f"{name}: moved {dx:+.1f}, {dy:+.1f}")
    return moved


def pose_area(pose, base, zone):
    """Where the pose differs from the base inside zone, closed into one area and grown past the outline.
    Returns the area and what differs in it (the arm itself, in either pose: not the hair around it)."""
    differs = (np.abs(pose - base).max(2) > 40) & zone
    area = cv2.morphologyEx(differs.astype(np.uint8), cv2.MORPH_CLOSE, np.ones((25, 25), np.uint8))
    n, lab, stats, _ = cv2.connectedComponentsWithStats(area, connectivity=8)
    big = np.isin(lab, [i for i in range(1, n) if stats[i, cv2.CC_STAT_AREA] > 400])
    near = cv2.dilate(big.astype(np.uint8), np.ones((41, 41), np.uint8)) > 0
    # small bits are redraw noise, unless they lie by the arm: fingertips that the closing did not join
    kept = big | np.isin(lab, np.unique(lab[near & (lab > 0)]))
    area = cv2.dilate(kept.astype(np.uint8), np.ones((15, 15), np.uint8))
    filled = area.copy()
    cv2.floodFill(filled, None, (0, 0), 1)   # holes are what the flood from the corner cannot reach
    return ((area | (1 - filled)) > 0) & zone, kept & zone


def framed(arr):
    """Cropped to the dialogue box, the bottom faded out."""
    out = arr[CROP[0]:CROP[1]].copy()
    ramp = np.linspace(1, 0, FADE) ** 1.5
    out[-FADE:, :, 3] = (out[-FADE:, :, 3] * ramp[:, None]).round().astype(np.uint8)
    return out


def main():
    masks = kit.part_masks(PATCHES, SIZE)
    art = load("edit-base")
    hair_zone = kit.poly_mask(HAIR_L, SIZE) | kit.poly_mask(HAIR_R, SIZE)
    src = kit.cut_out(art, hair_zone)
    layers = {}
    poses = {side: aligned(pose_name, art, BODY_ROI) for side, (_, pose_name) in ARMS.items()}
    areas, arms = {}, np.zeros(SIZE[::-1], bool)
    for side, (zone, _) in ARMS.items():
        areas[side], arm = pose_area(poses[side], art, kit.poly_mask(zone, SIZE))
        arms |= arm
    # the hanging hands lie on the hair, skin as warm as it: what a pose moves is arm, never a hair highlight
    base = src.copy()
    for name, poly in (("hair_l", HAIR_L), ("hair_r", HAIR_R)):
        layers[name], inside = kit.hair_layer(src, kit.poly_mask(poly, SIZE), HAIR_TOP, UNDERLAY, arms)
        base[inside] = 0
    for side, (_, pose_name) in ARMS.items():
        area, cut = areas[side], kit.cut_out(poses[side], hair_zone)
        if pose_name == "arm_wave":
            hand, wrist = kit.hand_mask(cut, HAND_SEED, WRIST_Y)
            layers["hand"] = kit.layer(cut, hand)
            layers["cuff"] = kit.layer(cut, kit.cuff_mask(cut, CUFF, wrist))
            plate = kit.cut_out(aligned(WAVE_NO_HAND, art, BODY_ROI), hair_zone)
            cut[hand] = plate[hand]
        layers[f"{side}_down"] = kit.layer(base, area)
        layers[f"{side}_{pose_name.split('_')[1]}"] = kit.layer(cut, area)
        base[area] = 0
    layers["base"] = base
    for part in PATCHES:
        own = kit.feather(PATCHES[part], SIZE)
        for name in kit.variants(SRC, part):
            variant, _ = kit.aligned_around(load(name), art, own)
            layers[name] = kit.patch(variant, src, masks[part], part in TONE_MATCHED)

    OUT.mkdir(parents=True, exist_ok=True)
    for old in OUT.glob("*.webp"):   # a variant no longer at the source
        if old.stem not in layers and old.stem != "shadow":
            old.unlink()
    still = framed(src)
    kit.save(still, STILL)
    # the dialogue's CSS drop-shadow(0 10px 24px #0007), at the ~0.48 css px per image px it is shown at
    kit.save(kit.shadow(still[..., 3], dy=21, sigma=25, colour=(0, 0, 0), opacity=0x77 / 255),
             OUT / "shadow.webp", quality=60, alpha_quality=60)
    for name, arr in layers.items():
        kit.save(framed(arr), OUT / f"{name}.webp")
    rest = ("hair_l", "hair_r", "base", "arm_r_down", "arm_l_down")
    mean, p99 = kit.proof([framed(layers[n]) for n in rest], still)
    print("rest stack vs still: mean", mean, "p99", p99)
    for f in [STILL, *sorted(OUT.glob("*.webp"))]:
        print(f.name, f.stat().st_size)


if __name__ == "__main__":
    main()
