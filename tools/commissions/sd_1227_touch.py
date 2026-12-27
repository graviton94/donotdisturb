"""Small hand touches on six 12-27 drawings before import: python3 sd_1227_touch.py <dir of originals> (changes them in place).
Stray line ends outside the hair go, narrow background gaps inside the white rim close, two broken outlines join."""
import pathlib, sys
import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage as nd
D = pathlib.Path(sys.argv[1]); W = (255, 255, 255); K = 180 / 396   # points are in a 396 px view of a 180 px square at (x, y)
POLY = {'a07': [((150, 580), (136, 146), (180, 158), (192, 178), (160, 200), (146, 208))],
        'g06': [((850, 340), (177, 126), (206, 138), (206, 164), (170, 160)), ((930, 540), (152, 78), (182, 78), (182, 135), (166, 128), (150, 119))],
        'g04': [((930, 740), (123, 78), (146, 78), (146, 106), (118, 106))]}
LINE = {'a08': [((950, 660), 10, (168, 278), (212, 324)), ((150, 1040), 24, (262, 243), (304, 242))]}
for n in ('a07', 'g06', 'a09', 'g04', 'a08'):
    im = Image.open(D / f'{n}.png').convert('RGB'); d = ImageDraw.Draw(im)
    at = lambda o, p: (o[0] + p[0] * K, o[1] + p[1] * K)
    for o, *pts in POLY.get(n, []): d.polygon([at(o, p) for p in pts], fill=W)
    for o, w, p, q in LINE.get(n, []): d.line([at(o, p), at(o, q)], fill=(12, 6, 6), width=round(w * K))
    a = np.asarray(im).copy(); k = np.minimum(a[..., 0], a[..., 2]).astype(int) - a[..., 1]; lab, _ = nd.label(k > 40); s = np.bincount(lab.ravel()); s[0] = 0; s[np.unique(lab[[0, -1]])] = 0
    for i in np.where((s > 20) & (s < 2500))[0]:
        m = lab == i
        if (k[m] > 200).mean() > .3: a[nd.binary_dilation(m, iterations=3) & (k > 4)] = 255; print(n, 'closed', s[i])
    Image.fromarray(a).save(D / f'{n}.png')
