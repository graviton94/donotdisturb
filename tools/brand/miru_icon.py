"""App icon from the Miru icon art (docs/design/brand/src/miru-icon-cut.png, magenta already removed).
  python3 tools/brand/miru_icon.py [preview_dir]
No frame: the launcher (and the Play Store) choose the mask shape, so the art sits on a full-bleed red sunburst.
Writes docs/design/brand/icon-512-{en,ko,ja,es,zh-TW}.png, legacy mipmap-*/ic_launcher.png, and the adaptive icon
(mipmap-*/ic_launcher_foreground.png + ic_launcher_background.png, mipmap-anydpi-v26/ic_launcher.xml).
Adaptive layers are 108dp with the visible part about the middle 72dp, so they are drawn 1.5x larger around the same picture."""
import sys, math, os
import numpy as np
from PIL import Image
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
N = 1024; A = N * 3 // 2; PAD = (A - N) // 2
RES = os.path.join(ROOT, 'app/src/main/res')
DENS = [('mdpi', 1), ('hdpi', 1.5), ('xhdpi', 2), ('xxhdpi', 3), ('xxxhdpi', 4)]
def rays(size, off, c1=(236, 70, 70), c2=(210, 52, 60), n=14, cx=.5, cy=.42):
  yy, xx = np.mgrid[0:size, 0:size]; X = (xx - off) / N; Y = (yy - off) / N
  ang = np.arctan2(Y - cy, X - cx)
  m = (np.floor((ang + math.pi) / (2*math.pi) * n * 2) % 2)[..., None]
  d = np.clip(np.hypot(X - cx, Y - cy) / .75, 0, 1.3)[..., None]
  base = (np.array(c1)*(1-m) + np.array(c2)*m) * (1 - .22*d)
  return Image.fromarray(np.dstack([np.clip(base, 0, 255), np.full((size, size, 1), 255)]).astype('uint8'), 'RGBA')
def art_layer(size, off):
  art = Image.open(os.path.join(ROOT, 'docs/design/brand/src/miru-icon-cut.png')).convert('RGBA')
  art = art.crop(art.getbbox()); sc = N * 0.96 / max(art.size)
  art = art.resize((round(art.width*sc), round(art.height*sc)), Image.LANCZOS)
  lay = Image.new('RGBA', (size, size), (0, 0, 0, 0))
  lay.alpha_composite(art, (off + (N - art.width)//2 + 14, off + N - art.height + 40))
  return lay
if __name__ == '__main__':
  ic = rays(N, 0); ic.alpha_composite(art_layer(N, 0))
  for lang in ('en', 'ko', 'ja', 'es', 'zh-TW'):
    ic.resize((512, 512), Image.LANCZOS).convert('RGB').save(os.path.join(ROOT, 'docs/design/brand', 'icon-512-%s.png' % lang))
  bg, fg = rays(A, PAD), art_layer(A, PAD)
  for d, k in DENS:
    dr = os.path.join(RES, 'mipmap-' + d)
    ic.resize((round(48*k),)*2, Image.LANCZOS).save(os.path.join(dr, 'ic_launcher.png'))
    s = round(108*k)
    bg.resize((s, s), Image.LANCZOS).convert('RGB').save(os.path.join(dr, 'ic_launcher_background.png'))
    fg.resize((s, s), Image.LANCZOS).save(os.path.join(dr, 'ic_launcher_foreground.png'))
  os.makedirs(os.path.join(RES, 'mipmap-anydpi-v26'), exist_ok=True)
  open(os.path.join(RES, 'mipmap-anydpi-v26/ic_launcher.xml'), 'w').write(
    '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
    '    <background android:drawable="@mipmap/ic_launcher_background" />\n    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
    '</adaptive-icon>\n')
  if len(sys.argv) > 1:
    ic.save(os.path.join(sys.argv[1], 'icon-1024.png'))
    full = bg.copy(); full.alpha_composite(fg); full.save(os.path.join(sys.argv[1], 'icon-adaptive-full.png'))
