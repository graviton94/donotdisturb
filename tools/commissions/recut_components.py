# Re-cut SD stickers by connected components (each component goes to the cell holding its centroid).
import sys, json, numpy as np
from PIL import Image
from scipy import ndimage
ROOT='/home/user/andpjt2'
sheet, cols, rows, prefix, outdir = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), sys.argv[4], sys.argv[5]
im = Image.open(sheet).convert('RGBA'); a = np.asarray(im)
H, W = a.shape[:2]; cw, ch = W/cols, H/rows
mask = a[...,3] > 48
lab, n = ndimage.label(mask, structure=np.ones((3,3)))
cms = ndimage.center_of_mass(mask, lab, range(1, n+1)); sizes = ndimage.sum(mask, lab, range(1, n+1))
cells = {}
for i,(cy,cx) in enumerate(cms):
    if sizes[i] < 30: continue
    c, r = int(cx // cw), int(cy // ch)
    cells.setdefault(r*cols+c, []).append(i+1)
report = []
for idx in range(cols*rows):
    comps = cells.get(idx, [])
    if not comps: continue
    m = np.isin(lab, comps)
    ys, xs = np.nonzero(m)
    x0,x1,y0,y1 = xs.min(), xs.max()+1, ys.min(), ys.max()+1
    r, c = divmod(idx, cols)
    gx0,gy0,gx1,gy1 = round(c*cw), round(r*ch), round((c+1)*cw), round((r+1)*ch)
    over = max(gx0-x0,0)+max(x1-gx1,0)+max(gy0-y0,0)+max(y1-gy1,0)
    # pixels of other cells' components inside this grid cell (strays the old cut kept)
    gm = mask[gy0:gy1, gx0:gx1] & ~m[gy0:gy1, gx0:gx1]
    stray = int(gm.sum())
    out = a[y0:y1, x0:x1].copy()
    keep = m[y0:y1, x0:x1]
    # soft edges: keep alpha around kept pixels (dilate 2px) so the outline isn't hard-cut
    soft = ndimage.binary_dilation(keep, iterations=2)
    out[...,3] = np.where(soft, out[...,3], 0)
    Image.fromarray(out).save(f'{outdir}/{prefix}{idx+1:02d}.png')
    report.append((f'{prefix}{idx+1:02d}', over, stray))
for r in report:
    if r[1] > 2 or r[2] > 40: print(*r)
