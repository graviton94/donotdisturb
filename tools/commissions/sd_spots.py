"""One-off clean-up after sd_clean_rim.py: leftovers inside the white rim, found by eye on 2026-12-26.
  python3 tools/commissions/sd_spots.py <in dir> <out dir> [name ...]"""
import glob, os, sys
import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage as nd
box = lambda x0, y0, x1, y1: [(x0, y0), (x1, y0), (x1, y1), (x0, y1)]
# (polygon, darkest value that still goes white)
SPOTS = {'a01': [(box(88, 199, 101, 217), 0), (box(373, 233, 383, 246), 0)], 'c11': [(box(351, 252, 361, 262), 0)],
  'g02': [(box(342, 220, 355, 237), 0), ([(343, 213), (359, 209), (361, 226), (356, 229), (343, 222)], 0)], 'j02': [(box(351, 219, 361, 226), 60)],
  'o02': [(box(106, 218, 130, 238), 170)], 'q02': [(box(99, 203, 113, 223), 150), (box(99, 223, 105, 231), 150)],
  'n05': [([(364, 90), (368, 90), (378, 104), (386, 107), (384, 112), (381, 119), (377, 119), (364, 108)], 0)],
  'b04': [(box(95, 145, 130, 190), 215)], 'b10p': [(box(368, 95, 392, 120), 215)], 'c04': [(box(340, 135, 366, 165), 215), (box(362, 200, 400, 236), 215)],
  'c08': [(box(356, 240, 376, 262), 215)], 'd11': [(box(312, 148, 346, 188), 215)], 'i06': [(box(284, 142, 332, 192), 215)],
  'k03': [(box(128, 106, 192, 168), 215)], 'p02': [(box(303, 128, 346, 178), 215)]}
INK = {'k02': [box(367, 197, 388, 214), box(372, 224, 386, 234)]}   # the slit between two marks: all dark instead of three grey stripes
DROP = {'h01': [(370, 70), (420, 70), (420, 140), (379, 140), (379, 128), (372, 121)]}   # a grey squiggle that read as dirt: the mark and its bump in the rim both go
for f in sorted(glob.glob(sys.argv[1] + '/*.webp')):
    n = os.path.basename(f)[:-5]
    if sys.argv[3:] and n not in sys.argv[3:]: continue
    im = Image.open(f).convert('RGBA'); a = np.asarray(im).copy(); mn, mx = a[..., :3].min(-1).astype(int), a[..., :3].max(-1).astype(int)
    def area(p): m = Image.new('L', im.size); ImageDraw.Draw(m).polygon(p, fill=1); return np.asarray(m).astype(bool)
    for p, lo in SPOTS.get(n, []): a[area(p) & (mx - mn < 34) & (mn >= lo) & (a[..., 3] > 200), :3] = 255
    for p in INK.get(n, []): a[area(p) & (mx - mn < 40) & (mn > 40), :3] = (44, 24, 20)
    if n in DROP:
        z = area(DROP[n]); lab, k = nd.label((a[..., 3] > 128) & (mn < 236) & ~z, np.ones((3, 3))); s = np.bincount(lab.ravel()); fig = lab == s[1:].argmax() + 1; z = area(box(350, 40, 430, 150)); d = nd.distance_transform_edt(~fig); a[z & ~fig, :3] = 255
        a[..., 3] = np.where(z, np.minimum(a[..., 3], np.clip((10.5 - d) * 255, 0, 255)), a[..., 3]).astype(np.uint8)
    Image.fromarray(a, 'RGBA').save(f'{sys.argv[2]}/{n}.webp', 'WEBP', quality=92, method=6)
