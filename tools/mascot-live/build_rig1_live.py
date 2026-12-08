"""Build the dialogue Miru (rig v1) still and its live layers from the commissioned art.

Source: docs/design/mascot/live/rig1/ (form B: edit-base.png on white, 887x1774, and same-canvas variants that
change one thing each: eye_*, mouth_*, brow_*, arm_wave, arm_phone, arm_wave_no_hand).

The art is cut at 720x1440 and the output cropped to the dialogue's calf framing, 720x1152 like the F cuts, the
bottom faded out. Every cut decision is made at that size (plan); the pixels are then rendered at SCALE times it from
the Real-ESRGAN x2 sources where upscale_sources.py has made them (render), so what inspect_live.py checked is what
ships, only sharper. All layers share one box, so the stack at rest equals the still:
  ui/mascot-f/rig1.webp     the still (shown first, and for reduce-motion or a failed load)
  ui/mascot-live/rig1/
    shadow                  baked drop shadow, the look of the dialogue's CSS drop-shadow (kept at the cut size)
    hair_l, hair_r          the long hair below HAIR_TOP, swayed by the page, over a hidden underlay of mirrored
                            hair; behind each hanging arm, the hair the pose art shows there
    base                    the figure without the hair masses and the arm areas
    arm_r_down, arm_r_wave  her right arm (viewer's left) hanging, or raised to wave; behind the waving hand it
                            shows the no-hand plate
    hand, cuff              the waving hand with its wrist, turned about the wrist, and its cuff drawn over it
    arm_l_down, arm_l_phone her left arm (viewer's right) hanging, or holding the phone
    mouth_*, eye_*, brow_*  patches over base; the edit base's own closed smile and open eyes are the rest face
The hair fades from pale pink, which no colour test tells from the sleeve, to orange, so colour only decides what is
hair inside the outlines of what can be in front of it (BODY, and each arm's outlines in ARMS); elsewhere in the
hair zones everything is hair, so no strand is left still while the rest sways.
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
SCALE = 1.5          # output px per cut px: cut decisions are made at 720 wide, pixels rendered at 1080

HAIR_TOP = 330
UNDERLAY = 30
# every tip, so none stays still; the inner sides run along the body, never through a strand
HAIR_L = [(0, HAIR_TOP), (300, HAIR_TOP), (300, 560), (250, 700), (270, 900), (0, 900)]
HAIR_R = [(480, HAIR_TOP), (720, HAIR_TOP), (720, 760), (560, 760), (530, 620), (495, 520), (480, 430)]
# where the body (sleeve, ribbon, skirt) reaches into each zone: only there does colour decide what is hair; the
# rest of the zone is all hair, as the hair runs from pale pink, which no colour test tells from the sleeve, to orange
# (the arm areas below have their own outlines)
BODY = ([(250, 560), (300, 560), (300, 900), (250, 900)],
        [(470, HAIR_TOP), (498, HAIR_TOP), (498, 400), (503, 430), (506, 500), (515, 560), (530, 700), (548, 862), (470, 900)])

BODY_ROI = (200, 880, 600, 1400)   # what arm variants are aligned on: skirt, legs and shoes
PATCHES = {   # mouth first: where areas overlap, the earlier part's patch shows the overlap
    "mouth": [(398, 216, 462, 274)],   # inside the skin: under the nose, above the chin line
    "eye": [(316, 158, 404, 234), (423, 136, 497, 214)],
    "brow": [(322, 118, 406, 172), (410, 96, 496, 150)],
}
TONE_MATCHED = {"mouth"}
# Each arm state is drawn from its own art over an area that holds the arm in either state and whatever the redraw
# changed around it (the bag): one art per state there, so nothing drawn twice meets in a seam. Hair is never part
# of it: in the area, only the hanging arm (and bag) of the edit base stays out of the hair layers, which take the
# hair the pose art shows behind it. The hanging arm is what is not hair-coloured inside its outline, plus the hand
# (filled from a palm pixel: fingers on hair pass for highlights); outside the outline, all of the area is hair
# (pale strands near the head are not hair-coloured).
ARMS = {   # side: area, pose variant, the hanging arm's outline in the edit base and its hand's pixels, the raised
           # arm's outline in the pose (all of it is arm: its pale sleeve and peach shading pass for hair by colour)
    "arm_r": dict(
        area=[(120, 180), (262, 180), (272, 330), (420, 345), (428, 480), (372, 540), (358, 640), (348, 712),
              (300, 760), (268, 800), (262, 860), (120, 860)],
        pose="arm_wave",
        down=[(295, 335), (430, 330), (430, 480), (375, 540), (360, 640), (350, 712), (300, 760), (270, 800),
              (262, 860), (130, 860), (130, 700), (160, 640), (185, 540), (230, 470), (262, 420)],
        hand=[(220, 760), (167, 815), (195, 815)],   # palm, and each finger the creases close off
        up=[(140, 322), (215, 322), (225, 345), (265, 340), (300, 330), (300, 420), (262, 470), (250, 495),
            (210, 508), (150, 470), (128, 380)]),
    "arm_l": dict(
        area=[(495, 200), (622, 200), (628, 450), (640, 560), (690, 720), (690, 862), (548, 862), (540, 760),
              (520, 730), (508, 640), (498, 540), (488, 400)],
        pose="arm_phone",
        down=[(498, 430), (518, 430), (530, 500), (545, 560), (568, 610), (600, 640), (625, 680), (690, 720),
              (690, 862), (548, 862), (540, 760), (520, 730), (508, 640), (498, 580)],
        hand=[(570, 770), (595, 802), (620, 805)],
        up=[(510, 300), (590, 300), (590, 390), (600, 450), (602, 495), (585, 555), (535, 580), (500, 565),
            (494, 460), (498, 410), (508, 340)]),
}
FADE_OUT = 6                      # px over which a pose layer fades out where it meets the base mid-drawing
STRAY = 400                       # px: a bit this small floating free of the figure is a leftover
STAND_IN = (128, 128, 128, 255)   # never hair-coloured: see the hair source below
WAVE_NO_HAND = "arm_wave_no_hand"
HAND_SEED = (168, 274)          # a palm pixel of the waving hand
WRIST_Y = 322                   # the hand layer stops here, hidden by the cuff
CUFF = (138, 304, 216, 374)


def load(name):
    return kit.load_rgb(SRC, name, SIZE)


def aligned(name, base, roi):
    moved, warp = kit.aligned(load(name), base, roi)
    print(f"{name}: moved {warp[0, 2]:+.1f}, {warp[1, 2]:+.1f}")
    return moved, warp


def framed(arr, k=SCALE):
    """Cropped to the dialogue box, the bottom faded out."""
    out = arr[round(CROP[0] * k):round(CROP[1] * k)].copy()
    fade = round(FADE * k)
    ramp = np.linspace(1, 0, fade) ** 1.5
    out[-fade:, :, 3] = (out[-fade:, :, 3] * ramp[:, None]).round().astype(np.uint8)
    return out


def plan():
    """Every cut decision, at the cut size: the background, which pixels go in which layer, how each variant is
    moved onto the edit base. This is what inspect_live.py checks."""
    art = load("edit-base")
    hair_zone = kit.poly_mask(HAIR_L, SIZE) | kit.poly_mask(HAIR_R, SIZE)
    bg = kit.background(art, hair_zone)
    src = kit.on_white(art, bg)
    hair_src = src.copy()
    zones = {name: kit.poly_mask(poly, SIZE) for name, poly in (("hair_l", HAIR_L), ("hair_r", HAIR_R))}
    coloured = np.zeros(SIZE[::-1], bool)
    for zone in zones.values():
        coloured |= kit.hair_masks(src, zone, HAIR_TOP, 0)[0]
    hanging = np.zeros(SIZE[::-1], bool)   # the hanging arms: in base, with the pose's hair behind them
    stand_in = np.zeros(SIZE[::-1], bool)
    colour_decides = np.logical_or.reduce([kit.poly_mask(poly, SIZE) for poly in BODY]
                                          + [kit.poly_mask(arm["area"], SIZE) for arm in ARMS.values()])
    forced = hair_zone & ~colour_decides & (src[..., 3] > 0)   # hair whatever its colour
    arms = {}
    for side, arm in ARMS.items():
        pose_name = arm["pose"]
        area = kit.poly_mask(arm["area"], SIZE)
        down = area & ((kit.poly_mask(arm["down"], SIZE) & ~coloured & (src[..., 3] > 0))
                       | np.logical_or.reduce([kit.outlined(src, seed)[0] for seed in arm["hand"]]))
        soft = (src[..., 3] > 0) & (src[..., 3] < 250)   # the arm's anti-aliased rim is the arm's, not hair
        down |= area & soft & (cv2.dilate(down.astype(np.uint8), np.ones((5, 5), np.uint8)) > 0)
        pose, warp = aligned(pose_name, art, BODY_ROI)
        pose_bg = kit.background(pose, hair_zone)
        cut = kit.on_white(pose, pose_bg)
        pose_hair = np.zeros(area.shape, bool)
        for zone in zones.values():
            pose_hair |= kit.hair_masks(cut, zone, HAIR_TOP, 0)[0]
        # behind the hanging arm, the hair source is the hair the pose art shows there; a solid part of the pose
        # there gets a stand-in that is never hair, so the hair layer grows its hidden underlay beneath it
        hair_src[down] = cut[down] * pose_hair[down][:, None]
        solid = down & ~pose_hair & ~pose_bg
        hair_src[solid] = STAND_IN
        stand_in |= solid
        forced |= (area & ~down & (src[..., 3] > 0)) | (down & pose_hair)
        hanging |= down
        # the pose layer: the raised arm, and what the pose shows where the hanging arm was (the bag behind it);
        # everything else stays the edit base's, so the two drawings only meet along those two outlines
        shown = ((area & kit.poly_mask(arm["up"], SIZE)) | (down & ~pose_hair)) & ~pose_bg
        arms[side] = dict(pose=pose_name, warp=warp, bg=pose_bg, down=down, hair=pose_hair, shown=shown)
        if pose_name == "arm_wave":
            hand, wrist = kit.hand_mask(cut, HAND_SEED, WRIST_Y)
            no_hand, no_hand_warp = aligned(WAVE_NO_HAND, art, BODY_ROI)
            arms[side].update(hand=hand, cuff=kit.cuff_mask(cut, CUFF, wrist), no_hand_warp=no_hand_warp,
                              no_hand_bg=kit.background(no_hand, hair_zone))
    hair = {name: kit.hair_masks(hair_src, zone, HAIR_TOP, UNDERLAY, stand_in, forced) for name, zone in zones.items()}
    in_hair = np.logical_or.reduce([inside for inside, _ in hair.values()])
    for a in arms.values():   # where the outlines cross the drawing (a shoulder), the pose fades out over the base
        a["shown"] = kit.faded_out(a["shown"], FADE_OUT, (src[..., 3] > 0) & ~in_hair & ~a["bg"] & ~a["hair"])
    faces = {}
    for part in PATCHES:
        own = kit.feather(PATCHES[part], SIZE)
        for name in kit.variants(SRC, part):
            faces[name] = (part, kit.aligned_around(load(name), art, own)[1])
    return dict(bg=bg, arms=arms, hair=hair, hanging=hanging, faces=faces, masks=kit.part_masks(PATCHES, SIZE))


def render(p, up):
    """The planned layers, in pixels from the upscaled sources (up: kit.Upscaled)."""
    src = up.cut(up.rgb("edit-base"), p["bg"])
    hair_src, layers = src.copy(), {}
    arms = {}
    for side, a in p["arms"].items():
        cut = up.cut(up.rgb(a["pose"], a["warp"]), a["bg"])
        down, pose_hair = up.mask(a["down"]), up.mask(a["hair"])
        hair_src[down] = cut[down] * pose_hair[down][:, None]
        if "hand" in a:
            hand = up.mask(a["hand"])
            layers["hand"] = kit.layer(cut, hand)
            layers["cuff"] = kit.layer(cut, up.mask(a["cuff"]))
            no_hand = up.cut(up.rgb(WAVE_NO_HAND, a["no_hand_warp"]), a["no_hand_bg"])
            cut[hand] = no_hand[hand]
        arms[side] = (cut, up.mask(a["down"]), up.soft(a["shown"]))
        uncovered = up.outside(a["pose"], a["shown"] > 0)
        if uncovered:
            print(f"warning: {uncovered} px of {side} lie outside {a['pose']}'s x2 crop")
    base = src.copy()
    hanging = up.mask(p["hanging"])
    for name, (inside, band) in p["hair"].items():
        # scaled as one, so no pixel between the hair and its underlay falls out of both
        inside, band = up.mask(inside), up.mask(inside | band)
        layers[name] = kit.hair_fill(hair_src, inside, band & ~inside)
        base[inside & ~hanging] = 0
    for side, (cut, down, shown) in arms.items():
        layers[f"{side}_down"] = kit.layer(base, down)
        layers[f"{side}_{ARMS[side]['pose'].split('_')[1]}"] = kit.weighted(cut, shown)
        base[down] = 0
    layers["base"] = base
    adopt_strays(layers)
    for name, (part, warp) in p["faces"].items():
        layers[name] = kit.patch(up.rgb(name, warp), src, up.soft(p["masks"][part]), part in TONE_MATCHED)
    return src, layers


def adopt_strays(layers):
    """Anything left floating once an arm is raised (the faint shadow the art draws by a hanging hand) belongs to
    that hanging arm: it moves into its down layer, so it shows only while the arm hangs."""
    for side, arm in ARMS.items():
        other = next(s for s in ARMS if s != side)
        raised = f"{side}_{arm['pose'].split('_')[1]}"
        names = ["hair_l", "hair_r", "base", f"{other}_down", raised] + (["hand", "cuff"] if "hand" in layers else [])
        stray = kit.detached(kit.stacked([layers[n] for n in names])[..., 3], STRAY)
        down = layers[f"{side}_down"]
        for name in ("hair_l", "hair_r", "base"):
            own = stray & (layers[name][..., 3] > 0)
            down[own & (down[..., 3] == 0)] = layers[name][own & (down[..., 3] == 0)]
            layers[name][own] = 0
        if stray.sum():
            print(f"{side}: {int(stray.sum())} px left floating when raised, moved to {side}_down")


def main():
    p = plan()
    src, layers = render(p, kit.Upscaled(SRC, SIZE, SCALE))
    OUT.mkdir(parents=True, exist_ok=True)
    for old in OUT.glob("*.webp"):   # a variant no longer at the source
        if old.stem not in layers and old.stem != "shadow":
            old.unlink()
    still = framed(src)
    kit.save(still, STILL)
    # the dialogue's CSS drop-shadow(0 10px 24px #0007), at the ~0.48 css px per 720-wide px it is shown at; a blur,
    # so it is kept at the cut size and scaled up by the page with the rest
    alpha = framed(kit.on_white(load("edit-base"), p["bg"]), 1)[..., 3]
    kit.save(kit.shadow(alpha, dy=21, sigma=25, colour=(0, 0, 0), opacity=0x77 / 255),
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
