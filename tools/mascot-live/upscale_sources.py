"""Upscale the commissioned live-Miru sources x2 with Real-ESRGAN (tools/commissions/esrgan_np.py), before cutting.

Only what a build takes from each image goes through the network: the whole edit base, the face area of an
expression variant, the arm's area of an arm variant. The rest of a variant is never shown, so the build fills
it with a plain Lanczos x2 (see live_kit.load_rgb). Runs on CPU: the edit base takes about 25 minutes, a face
crop a few. Already-done images are skipped, so the run can be stopped and started again.

Output per set: <set>/x2/<name>.webp (lossless) and <set>/x2/boxes.json, the crop box of each in source pixels
(null for a whole image).

Run: python3 tools/mascot-live/upscale_sources.py <RealESRGAN_x4plus_anime_6B.pth> [set ...]
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "commissions"))
import esrgan_np  # noqa: E402

LIVE = Path(__file__).resolve().parents[2] / "docs/design/mascot/live"
CUT_W = 720   # the boxes below are in the 720-wide cut the build scripts use
FACE = (230, 20, 590, 370)
SETS = {   # set: [(name prefix, box or None)], first match wins
    "rig1": [("edit-base", None), ("eye_", FACE), ("mouth_", FACE), ("brow_", FACE),
             ("arm_wave", (0, 120, 460, 960)), ("arm_phone", (440, 150, 720, 960))],
    "rig1-v2": [("edit-base", None), ("eye_", FACE), ("mouth_", FACE), ("brow_", FACE),
                ("arm_wave", (0, 120, 460, 960)), ("arm_phone", (440, 150, 720, 960))],
    "rig1-hanbok": [("edit-base", None), ("arm_wave", (0, 120, 460, 960)), ("arm_phone", (440, 150, 720, 960))],
    "title-v3": [("edit-base", None), ("eye_", FACE), ("mouth_", FACE)],
    "live2d": [("base", None)],
}


def box_for(name, rules):
    return next((box for prefix, box in rules if name.startswith(prefix)), "skip")


def main(weights, sets):
    sd = {k: v.astype(np.float32) for k, v in esrgan_np._load_pth(weights).items()}
    for set_name in sets:
        src, rules = LIVE / set_name, SETS[set_name]
        out = src / "x2"
        out.mkdir(exist_ok=True)
        boxes_file = out / "boxes.json"
        boxes = json.loads(boxes_file.read_text()) if boxes_file.exists() else {}
        for path in sorted(p for p in src.iterdir() if p.is_file()):
            box = box_for(path.stem, rules)
            if box == "skip" or (out / f"{path.stem}.webp").exists():
                continue
            im = Image.open(path).convert("RGB")
            k = im.width / CUT_W
            px = None if box is None else [round(v * k) for v in box]
            if px:
                im = im.crop(px)
            rgb = np.ascontiguousarray((np.asarray(im, np.float32) / 255).transpose(2, 0, 1))
            big = (esrgan_np.upscale(sd, rgb).transpose(1, 2, 0) * 255 + .5).astype(np.uint8)
            Image.fromarray(big).resize((im.width * 2, im.height * 2), Image.LANCZOS) \
                .save(out / f"{path.stem}.webp", lossless=True, method=6)
            boxes[path.stem] = px
            boxes_file.write_text(json.dumps(boxes, indent=1, sort_keys=True))
            print(f"done {set_name}/{path.stem} {px}", flush=True)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2:] or list(SETS))
