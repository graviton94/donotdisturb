"""Build the dialogue Miru (rig v1) still and its live layers from the commissioned art.

Source: docs/design/mascot/live/rig1/ (form B: edit-base.png on white, 887x1774, and same-canvas variants that
change one thing each: eye_*, mouth_*, brow_*, arm_wave, arm_phone, arm_wave_no_hand).

The art is cut at 720x1440 and the output cropped to the dialogue's calf framing, 720x1152 like the F cuts, the
bottom faded out. All layers share that box, so the stack at rest equals the still:
  ui/mascot-f/rig1.webp     the still (shown first, and for reduce-motion or a failed load)
  ui/mascot-live/rig1/
    shadow                  baked drop shadow, the look of the dialogue's CSS drop-shadow
    hair_l, hair_r          long hair masses with an inpainted underlay, swayed by the page; under the hanging
                            hands, the hair the pose art shows there
    base                    the figure without the hair masses and without either hanging arm (the pose art fills in)
    arm_r_down, arm_r_wave  her right arm (viewer's left) hanging, or raised to wave; behind the waving hand it
                            shows the no-hand plate
    hand, cuff              the waving hand, turned about the wrist, and its cuff drawn over the wrist
    arm_l_down, arm_l_phone her left arm (viewer's right) hanging, or holding the phone
    mouth_*, eye_*, brow_*  patches over base; the edit base's own closed smile and open eyes are the rest face
Each arm is only the arm, its mask snapped to its drawn outline, so hair and the bag around it stay in the layers
that move with them (an arm area grown into the hair would hold a piece of it still while the rest sways).
Variants come back shifted, so each is aligned first:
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
CROP = (0, 1152)     # rows kept: from the top (the buns reach row 10) to mid-calf, the F cuts' 720x1152 box
FADE = 90            # px at the bottom faded to transparent, as the F cuts are

HAIR_TOP = 330
UNDERLAY = 30
HAIR_L = [(0, HAIR_TOP), (300, HAIR_TOP), (300, 560), (250, 700), (270, 900), (0, 900)]   # every tip, so none stays still
HAIR_R = [(500, HAIR_TOP), (720, HAIR_TOP), (720, 760), (560, 760), (545, 520), (505, 430)]

BODY_ROI = (200, 880, 600, 1400)   # what arm variants are aligned on: skirt, legs and shoes
PATCHES = {   # mouth first: where areas overlap, the earlier part's patch shows the overlap
    "mouth": [(398, 216, 462, 274)],   # inside the skin: under the nose, above the chin line
    "eye": [(316, 158, 404, 234), (423, 136, 497, 214)],
    "brow": [(322, 118, 406, 172), (410, 96, 496, 150)],
}
TONE_MATCHED = {"mouth"}
# Each arm state is drawn from its own art over an area that holds the arm in either state and whatever the redraw
# changed around it (the bag): one art per state there, so nothing drawn twice meets in a seam. Hair is never part
# of it: it stays in the hair layers, which also take the hair a pose art shows where the edit base has none
# (under the hanging hand), so nothing static is left in the hair when it sways.
ARMS = {   # side: (area, pose variant)
    "arm_r": ([(120, 180), (262, 180), (272, 330), (420, 345), (428, 480), (372, 540), (358, 640), (348, 712),
               (300, 760), (268, 800), (262, 860), (120, 860)], "arm_wave"),
    "arm_l": ([(495, 200), (622, 200), (628, 450), (640, 560), (690, 720), (690, 862), (548, 862), (540, 760),
               (520, 730), (508, 640), (498, 540), (488, 400)], "arm_phone"),
}
STAND_IN = (128, 128, 128, 255)   # never hair-coloured: see the hair source below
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
    layers, hair_src, poses = {}, src.copy(), {}
    hidden_hair = np.zeros(SIZE[::-1], bool)   # hair only a pose shows: where the edit base has the hanging arm
    stand_in = np.zeros(SIZE[::-1], bool)
    zones = {name: kit.poly_mask(poly, SIZE) for name, poly in (("hair_l", HAIR_L), ("hair_r", HAIR_R))}
    for side, (area_poly, pose_name) in ARMS.items():
        area = kit.poly_mask(area_poly, SIZE)
        pose = aligned(pose_name, art, BODY_ROI)
        cut = kit.cut_out(pose, hair_zone)
        pose_hair = np.zeros(area.shape, bool)
        for zone in zones.values():
            pose_hair |= kit.hair_layer(cut, zone, HAIR_TOP, 0)[1]
        poses[side] = (area, cut, pose_hair)
        # where the arm hangs in the edit base, the hair source is the hair the pose art shows there (no fingertip
        # is left in the hair to show once the arm is raised); anything else there is a solid stand-in that the
        # hair layer leaves out (it is never shown) but grows its hidden underlay beneath, as under any body part
        moved = (np.abs(pose - art).max(2) > 40).astype(np.uint8)
        moved = area & (cv2.dilate(moved, np.ones((5, 5), np.uint8)) > 0)   # with the soft rim of what moved
        moved |= area & (cut[..., 3] == 0)   # background in the pose: nothing there is hair (a white cuff on white)
        solid = moved & ~pose_hair & (cut[..., 3] > 0)
        hair_src[moved] = cut[moved] * pose_hair[moved][:, None]
        hair_src[solid] = STAND_IN
        stand_in |= solid
        hidden_hair |= moved
    base = src.copy()
    for name, zone in zones.items():
        layers[name], inside = kit.hair_layer(hair_src, zone, HAIR_TOP, UNDERLAY, stand_in)
        base[inside & ~hidden_hair] = 0
    for side, (area, cut, pose_hair) in poses.items():
        pose_name = ARMS[side][1]
        if pose_name == "arm_wave":
            hand, wrist = kit.hand_mask(cut, HAND_SEED, WRIST_Y)
            layers["hand"] = kit.layer(cut, hand)
            layers["cuff"] = kit.layer(cut, kit.cuff_mask(cut, CUFF, wrist))
            no_hand = kit.cut_out(aligned(WAVE_NO_HAND, art, BODY_ROI), hair_zone)
            cut[hand] = no_hand[hand]
        layers[f"{side}_down"] = kit.layer(base, area)
        layers[f"{side}_{pose_name.split('_')[1]}"] = kit.layer(cut, area & ~pose_hair)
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
