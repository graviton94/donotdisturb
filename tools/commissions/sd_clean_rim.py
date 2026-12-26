"""Clean the edge of finished SD stickers: the light seam inside the double dark outline is filled, faint marks in the white rim go white.
  python3 tools/commissions/sd_clean_rim.py <out dir> <sticker.webp> [...]
Only pixels within 9 px of the white rim, and the rim itself, can change. Safe to run twice."""
import os, sys
import numpy as np
from PIL import Image
from scipy import ndimage as nd
DARK = np.array([44, 24, 20.])
S8 = np.ones((3, 3))
def disk(r): y, x = np.ogrid[-r:r + 1, -r:r + 1]; return x * x + y * y <= r * r + 1
def touching(mask, seed):
    lab, _ = nd.label(mask, S8); k = np.unique(lab[seed & mask]); return np.isin(lab, k[k > 0])
def clean(im, drop=0):
    a = np.asarray(im.convert('RGBA')).astype(float); rgb = a[..., :3].copy(); al = a[..., 3]
    mn, mx = rgb.min(-1), rgb.max(-1); edge = nd.binary_dilation(al < 128, S8, 3)
    rim = touching((al > 0) & (mn > 224) & (mx - mn < 16), edge) | (al < 200)
    rgb[rim] = 255
    d = nd.distance_transform_edt(~rim); lum = rgb.mean(-1); near = (d > 1) & (d <= 9)
    low = nd.grey_opening(lum, footprint=disk(2)); seam = near & (low < 85) & (lum - low > 6) & (rgb.max(-1) - rgb.min(-1) < 60)
    t = np.clip((85 - low) / 40, 0, 1)[..., None]; rgb = np.where(seam[..., None], rgb * (1 - t) + np.minimum(rgb, DARK + 6) * t, rgb)
    bits = []
    lab, n = nd.label(~rim & (al > 200), S8)   # islands in the rim: small and colourless ones are leftovers
    for i, sl in enumerate(nd.find_objects(lab), 1):
        m = lab[sl] == i; c = (mx - mn)[sl][m]
        if m.sum() < 420 and np.percentile(c, 90) < 40: bits.append((int(m.sum()), sl[1].start, sl[0].start, sl[1].stop, sl[0].stop)); 
        if m.sum() < drop and np.percentile(c, 90) < 40: rgb[sl][m] = 255
    return Image.fromarray(np.dstack([rgb, al]).clip(0, 255).round().astype(np.uint8), 'RGBA'), int(seam.sum()), bits
if __name__ == '__main__':
    for f in sys.argv[2:]:
        o, n, bits = clean(Image.open(f)); o.save(os.path.join(sys.argv[1], os.path.basename(f)), 'WEBP', quality=92, method=6); print(os.path.basename(f)[:-5], n, bits)
