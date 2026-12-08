"""Build the title Miru (v2) still and its live layers from the commissioned art.

Source: docs/design/mascot/live/title-v2/ (form B of the commission standard: one edit base on white, 887x1774,
plus same-canvas variants that change one thing each, e.g. mouth_o.webp).

Every cut decision is made at 720x1440 (plan); the pixels are rendered at SCALE times it from the Real-ESRGAN x2
sources where upscale_sources.py has made them (render). All layers share one box, so the stack at rest equals the
still:
  ui/mascot-f/title_v2.webp           the still (shown first, and for reduce-motion or a failed load)
  ui/mascot-live/title-v2/
    shadow    the still's drop shadow, baked so the page moves it instead of filtering every frame (cut size)
    hair_l/r  long hair below HAIR_TOP, over a hidden underlay of mirrored hair, swayed by the page
    base      the figure without the hair masses and the waving hand; behind the hand, the no_hand variant
    hand      the waving hand, wrist reaching into the cuff, turned by the page about the wrist
    cuff      the sleeve cuff again, drawn over the hand so the wrist stays inside it
    mouth_*   one patch per other mouth, only around the mouth, laid over base
    eye_*     one patch per eye variant, only around each eye, laid over base (base has open eyes)
The rest face (REST) is baked into the still and base; the edit base's own mouth becomes a patch like any other.
Colour only decides what is hair inside the outline of what can be in front of it (BODY); elsewhere in the hair
zones everything is hair, so no strand is left still while the rest sways.

Run: python3 tools/mascot-live/build_title_live.py   (Pillow, numpy, opencv-python-headless)
Then python3 tools/game-page/build.py. Coordinates below are in the 720x1440 cut.
"""
from pathlib import Path

import numpy as np

import live_kit as kit

ROOT = Path(__file__).resolve().parents[2]
SRC = ROOT / "docs/design/mascot/live/title-v2"
STILL = ROOT / "tools/game-page/ui/mascot-f/title_v2.webp"
OUT = ROOT / "tools/game-page/ui/mascot-live/title-v2"
SIZE = (720, 1440)
SCALE = 1.5        # output px per cut px

HAIR_TOP = 380     # skew origin of both hair layers (the page's transform-origin y = HAIR_TOP / 1440)
UNDERLAY = 30      # px of mirrored hair hidden under the body, wider than the widest sway
HAIR_L = [(0, HAIR_TOP), (300, HAIR_TOP), (300, 880), (0, 880)]
HAIR_R = [(480, HAIR_TOP), (720, HAIR_TOP), (720, 720), (480, 720)]
# where the sleeves, bag, ribbon and skirt reach into the zones: only there does colour decide what is hair
BODY = ([(200, HAIR_TOP), (300, HAIR_TOP), (300, 880), (230, 880), (225, 800), (175, 720), (160, 600), (170, 520),
         (205, 470)],
        [(480, HAIR_TOP), (545, HAIR_TOP), (545, 480), (560, 550), (585, 610), (605, 660), (610, 720), (480, 720)])
HAND_SEED = (270, 300)          # a palm pixel: the hand is the region the dark outline closes around it
WRIST_Y = 372                   # below this only the wrist in the cuff's opening stays in the hand
CUFF = (205, 345, 320, 425)     # box around the cuff: its pixels, minus the wrist in its opening, go on top
# each variant is taken from these ellipses only, feathered at the rim, so drift elsewhere in it is dropped
PATCHES = {
    "mouth": [(393, 212, 497, 293)],
    "eye": [(336, 146, 438, 236), (440, 136, 534, 230)],   # each eye on its own: the bangs between them stay
}
TONE_MATCHED = {"mouth"}   # parts whose area rim is plain skin (an eye's rim crosses hair, so its mean means nothing)
EDIT_BASE_SHOWS = {"mouth": "mouth_wide"}   # what the edit base itself has, as a variant name
REST = {"mouth": "mouth_small"}             # what the still and base show


def source(name):
    return "edit-base" if name in EDIT_BASE_SHOWS.values() else name


def with_rest(load, masks):
    """The edit base with the rest face (REST) laid in."""
    art = load("edit-base")
    for part, name in REST.items():
        rest = load(source(name))
        if part in TONE_MATCHED:
            rest = kit.tone_matched(rest, art, masks[part])
        art = art * (1 - masks[part][..., None]) + rest * masks[part][..., None]
    return art


def plan():
    """Every cut decision, at the cut size. This is what inspect_live.py checks."""
    masks = kit.part_masks(PATCHES, SIZE)
    art = with_rest(lambda name: kit.load_rgb(SRC, name, SIZE), masks)
    hair_zone = kit.poly_mask(HAIR_L, SIZE) | kit.poly_mask(HAIR_R, SIZE)
    bg = kit.background(art, hair_zone)
    src = kit.on_white(art, bg)
    colour_decides = np.logical_or.reduce([kit.poly_mask(poly, SIZE) for poly in BODY])
    forced = hair_zone & ~colour_decides & (src[..., 3] > 0)
    hair = {name: kit.hair_masks(src, kit.poly_mask(poly, SIZE), HAIR_TOP, UNDERLAY, hair=forced)
            for name, poly in (("hair_l", HAIR_L), ("hair_r", HAIR_R))}
    hand, wrist = kit.hand_mask(src, HAND_SEED, WRIST_Y)
    has_plate = any(SRC.glob("no_hand.*"))
    return dict(bg=bg, masks=masks, hair=hair, hand=hand, cuff=kit.cuff_mask(src, CUFF, wrist),
                plate_bg=kit.background(kit.load_rgb(SRC, "no_hand", SIZE), hair_zone) if has_plate else None)


def render(p, up):
    """The planned layers, in pixels from the upscaled sources (up: kit.Upscaled)."""
    masks = {part: up.soft(m) for part, m in p["masks"].items()}
    src = up.cut(with_rest(up.rgb, masks), p["bg"])
    base, layers = src.copy(), {}
    for name, (inside, band) in p["hair"].items():
        inside, band = up.mask(inside), up.mask(inside | band)   # scaled as one: no pixel falls out of both
        layers[name] = kit.hair_fill(src, inside, band & ~inside)
        base[inside] = 0
    hand = up.mask(p["hand"])
    layers["hand"] = kit.layer(src, hand)
    layers["cuff"] = kit.layer(src, up.mask(p["cuff"]))
    plate = up.cut(up.rgb("no_hand"), p["plate_bg"]) if p["plate_bg"] is not None else kit.behind(base, hand)
    base[hand] = plate[hand]
    layers["base"] = base
    for part in PATCHES:
        names = set(kit.variants(SRC, part)) | ({EDIT_BASE_SHOWS[part]} if part in EDIT_BASE_SHOWS else set())
        for name in sorted(names - {REST.get(part)}):
            layers[name] = kit.patch(up.rgb(source(name)), src, masks[part], part in TONE_MATCHED)
    return src, layers


def main():
    p = plan()
    src, layers = render(p, kit.Upscaled(SRC, SIZE, SCALE))
    OUT.mkdir(parents=True, exist_ok=True)
    for old in OUT.glob("*.webp"):   # the rest face, or a variant no longer at the source
        if old.stem not in layers and old.stem != "shadow":
            old.unlink()
    kit.save(src, STILL)
    # a blur, so it is kept at the cut size and scaled up by the page with the rest
    kit.save(kit.shadow(kit.on_white(kit.load_rgb(SRC, "edit-base", SIZE), p["bg"])[..., 3]),
             OUT / "shadow.webp", quality=60, alpha_quality=60)
    for name, arr in layers.items():
        kit.save(arr, OUT / f"{name}.webp")
    mean, p99 = kit.proof([layers[n] for n in ("hair_l", "hair_r", "base", "hand", "cuff")], src)
    print("rest stack vs still: mean", mean, "p99", p99)
    for f in [STILL, *sorted(OUT.glob("*.webp"))]:
        print(f.name, f.stat().st_size)


if __name__ == "__main__":
    main()
