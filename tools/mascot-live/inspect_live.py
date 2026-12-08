"""Inspect a built live Miru before it ships: the checks that catch a bad cut.

  holes      transparent pockets enclosed by the figure (a clock face or a pocket taken for background)
  outline    share of the cut edge with no drawn line within 3 px (an edge cut through a part, not along it)
  top/sides  figure pixels on the canvas edge (art cut off by the crop)
  floating   per pose, at rest: pixels in bits detached from the figure (a leftover of a part that moved away)
  poses      every pose at both ends of the sway and the wave, on magenta, written as a sheet to look at:
             a hole or a piece left behind shows as magenta or as a fragment off the hair

Run: python3 tools/mascot-live/inspect_live.py <out_dir> [rig1|title-v2]
The sheet is <out_dir>/<set>-poses.png; the numbers are printed. Mirrors the page's CSS (LIVE_RIG / LIVE_TITLE).
"""
import math
import sys
from pathlib import Path

import cv2
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
UI = ROOT / "tools/game-page/ui"
HAIR_SWAY = ((1.6, -1.4), (-2.4, 2.2))   # ll-hl / ll-hr keyframe ends, degrees of skewX
WAVE = (-5, 3.5)                         # ll-wave ends, degrees
SETS = {   # still, layer dir, hair origin y, wrist (x, y), poses (layers back to front)
    "rig1": ("mascot-f/rig1.webp", "mascot-live/rig1", .2865, (.2444, .2795), {
        "rest": ["hair_l", "hair_r", "base", "arm_r_down", "arm_l_down"],
        "wave": ["hair_l", "hair_r", "base", "arm_r_wave", "arm_l_down", "hand", "cuff"],
        "phone": ["hair_l", "hair_r", "base", "arm_r_down", "arm_l_phone"],
    }),
    "title-v2": ("mascot-f/title_v2.webp", "mascot-live/title-v2", .2639, (.3681, .2583), {
        "rest": ["hair_l", "hair_r", "base", "hand", "cuff"],
    }),
}


def rgba(path):
    return np.asarray(Image.open(path).convert("RGBA"))


def holes(alpha):
    min_area = 15 * (alpha.shape[1] / 720) ** 2
    clear = (alpha < 128).astype(np.uint8)
    n, lab, stats, _ = cv2.connectedComponentsWithStats(clear, connectivity=4)
    edge = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]])))
    return [tuple(stats[i, :5]) for i in range(1, n) if i not in edge and stats[i, 4] > min_area]


def outline_gaps(still):
    k = still.shape[1] / 720   # the checks are set at 720 wide
    fade_rows, reach = round(90 * k), round(7 * k) | 1
    a, lum = still[..., 3], still[..., :3].mean(2)
    solid = (a > 128).astype(np.uint8)
    edge = (solid > 0) & (cv2.erode(solid, np.ones((3, 3), np.uint8)) == 0)
    edge[-fade_rows:] = False
    line = cv2.dilate(((lum < 120) & (a > 60)).astype(np.uint8), np.ones((reach, reach), np.uint8)) > 0
    return edge.sum(), (edge & ~line).sum()


def moved(layer, name, sway, wave, hair_y, wrist):
    h, w = layer.shape[:2]
    if name in ("hair_l", "hair_r"):
        t = math.tan(math.radians(sway[0 if name == "hair_l" else 1]))
        return cv2.warpAffine(layer, np.float32([[1, t, -t * hair_y * h], [0, 1, 0]]), (w, h), flags=cv2.INTER_LINEAR)
    if name == "hand":
        return cv2.warpAffine(layer, cv2.getRotationMatrix2D((wrist[0] * w, wrist[1] * h), -wave, 1), (w, h),
                              flags=cv2.INTER_LINEAR)
    return layer


def main(out, set_name):
    still_path, layer_dir, hair_y, wrist, poses = SETS[set_name]
    still = rgba(UI / still_path)
    a = still[..., 3]
    print(f"{set_name}: {still.shape[1]}x{still.shape[0]}")
    for x, y, w, h, area in holes(a):
        print(f"  hole at {x},{y} {w}x{h} ({area} px)")
    total, gaps = outline_gaps(still)
    print(f"  edge without a line: {gaps} of {total} px ({gaps / total:.1%})")
    print(f"  figure px on the top / left / right edge: {(a[0] > 0).sum()} / {(a[:, 0] > 0).sum()} / {(a[:, -1] > 0).sum()}")
    layers = {}
    for pose, names in poses.items():
        stack = np.zeros(still.shape[:2], np.uint8)
        for name in names:
            layer = layers.setdefault(name, rgba(UI / layer_dir / f"{name}.webp"))
            stack = np.maximum(stack, layer[..., 3])
        n, lab, stats, _ = cv2.connectedComponentsWithStats((stack > 0).astype(np.uint8), connectivity=8)
        print(f"  {pose}: floating px {int(stats[1:, 4].sum() - stats[1:, 4].max()) if n > 1 else 0}")
    tiles = []
    for pose, names in poses.items():
        for sway, wave in zip(HAIR_SWAY, WAVE):
            frame = Image.new("RGBA", still.shape[1::-1], (255, 0, 255, 255))
            for name in names:
                layer = layers.setdefault(name, rgba(UI / layer_dir / f"{name}.webp"))
                frame.alpha_composite(Image.fromarray(moved(layer, name, sway, wave, hair_y, wrist)))
            tiles.append(np.asarray(frame.convert("RGB")))
    sheet = np.hstack(tiles)
    Path(out).mkdir(parents=True, exist_ok=True)
    Image.fromarray(sheet).save(Path(out) / f"{set_name}-poses.png")
    print(f"  poses sheet: {Path(out) / f'{set_name}-poses.png'} ({len(tiles)} frames)")


if __name__ == "__main__":
    for name in sys.argv[2:] or list(SETS):
        main(sys.argv[1], name)
