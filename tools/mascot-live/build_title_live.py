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

import numpy as np

import live_kit as kit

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


def load(name):
    return kit.load_rgb(SRC, "edit-base" if name in EDIT_BASE_SHOWS.values() else name, SIZE)


def main():
    masks = kit.part_masks(PATCHES, SIZE)
    art = load("edit-base")
    for part, name in REST.items():
        rest = load(name)
        if part in TONE_MATCHED:
            rest = kit.tone_matched(rest, art, masks[part])
        art = art * (1 - masks[part][..., None]) + rest * masks[part][..., None]
    hair_zone = kit.poly_mask(HAIR_L, SIZE) | kit.poly_mask(HAIR_R, SIZE)
    src = kit.cut_out(art, hair_zone)
    kit.save(src, STILL)
    OUT.mkdir(parents=True, exist_ok=True)
    kit.save(kit.shadow(src[..., 3]), OUT / "shadow.webp", quality=60, alpha_quality=60)
    base = src.copy()
    layers = {}
    for name, poly in (("hair_l", HAIR_L), ("hair_r", HAIR_R)):
        layers[name], inside = kit.hair_layer(src, kit.poly_mask(poly, SIZE), HAIR_TOP, UNDERLAY)
        base[inside] = 0
    hand, wrist = kit.hand_mask(src, HAND_SEED, WRIST_Y)
    layers["hand"] = kit.layer(src, hand)
    layers["cuff"] = kit.layer(src, kit.cuff_mask(src, CUFF, wrist))
    plate = kit.cut_out(load("no_hand"), hair_zone) if any(SRC.glob("no_hand.*")) else kit.behind(base, hand)
    base[hand] = plate[hand]
    layers["base"] = base
    for name, arr in layers.items():
        kit.save(arr, OUT / f"{name}.webp")
    for part in PATCHES:
        names = set(kit.variants(SRC, part)) | ({EDIT_BASE_SHOWS[part]} if part in EDIT_BASE_SHOWS else set())
        for name in sorted(names - {REST.get(part)}):
            kit.save(kit.patch(load(name), src, masks[part], part in TONE_MATCHED), OUT / f"{name}.webp")
        for old in OUT.glob(f"{part}_*.webp"):   # the rest face, or a variant no longer at the source
            if old.stem not in names or old.stem == REST.get(part):
                old.unlink()
    mean, p99 = kit.proof([layers[n] for n in ("hair_l", "hair_r", "base", "hand", "cuff")], src)
    print("rest stack vs still: mean", mean, "p99", p99)
    for f in [STILL, *sorted(OUT.glob("*.webp"))]:
        print(f.name, f.stat().st_size)


if __name__ == "__main__":
    main()
