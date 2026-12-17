"""App icon from the Miru icon art (docs/design/brand/src/miru-icon-cut.png, magenta already removed).
  python3 tools/brand/miru_icon.py [out_dir_for_preview]
Red sunburst background + rounded frame drawn over the art (the frame may cover the edge of the art).
Writes docs/design/brand/icon-512-{en,ko,ja,es,zh-TW}.png and every mipmap*/ic_launcher.png."""
import sys, math, glob, os
import numpy as np
from PIL import Image, ImageDraw
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
N = 1024
INK = (42, 14, 12, 255); GOLD = (255, 200, 40, 255); GOLD_D = (214, 140, 16, 255)
def rays(c1, c2, n=14, cx=.5, cy=.42):
  yy, xx = np.mgrid[0:N, 0:N]; ang = np.arctan2(yy - N*cy, xx - N*cx)
  m = (np.floor((ang + math.pi) / (2*math.pi) * n * 2) % 2)[..., None]
  d = np.clip(np.hypot(xx/N - cx, yy/N - cy) / .75, 0, 1)[..., None]      # a little darker toward the corners
  base = (np.array(c1)*(1-m) + np.array(c2)*m) * (1 - .22*d)
  return Image.fromarray(np.dstack([base, np.full((N, N, 1), 255)]).astype('uint8'), 'RGBA')
def rr(box, r, fill): im = Image.new('L', (N, N), 0); ImageDraw.Draw(im).rounded_rectangle(box, r, fill=fill); return im
def build():
  art = Image.open(os.path.join(ROOT, 'docs/design/brand/src/miru-icon-cut.png')).convert('RGBA')
  bb = art.getbbox(); art = art.crop(bb)
  sc = N * 0.96 / max(art.size); art = art.resize((round(art.width*sc), round(art.height*sc)), Image.LANCZOS)
  ic = rays((236, 70, 70), (210, 52, 60))
  ic.alpha_composite(art, ((N - art.width)//2 + 14, N - art.height + 40))    # bigger than the tile: frame and bottom crop it
  R, w1, w2, w3 = 210, 22, 30, 10                                            # corner radius; ink, gold, inner ink widths
  frame = Image.new('RGBA', (N, N), (0, 0, 0, 0)); d = ImageDraw.Draw(frame)
  d.rectangle((0, 0, N-1, N-1), fill=INK)
  d.rounded_rectangle((w1, w1, N-1-w1, N-1-w1), R-w1, fill=GOLD)
  g = Image.new('RGBA', (N, N), GOLD_D); frame.paste(g, (0, 0), rr((w1, w1+w2//2, N-1-w1, N-1-w1), R-w1, 255))   # lower half of the band darker = bevel
  frame.paste(Image.new('RGBA', (N, N), GOLD), (0, 0), rr((w1, w1, N-1-w1, N-1-w1-w2//2), R-w1, 255))
  frame.paste(Image.new('RGBA', (N, N), INK), (0, 0), rr((w1+w2, w1+w2, N-1-w1-w2, N-1-w1-w2), R-w1-w2, 255))
  hole = rr((w1+w2+w3, w1+w2+w3, N-1-w1-w2-w3, N-1-w1-w2-w3), R-w1-w2-w3, 255)
  frame.putalpha(Image.fromarray(np.where(np.asarray(hole) > 127, 0, np.asarray(frame)[..., 3]).astype('uint8')))
  ic.alpha_composite(frame)
  # corners outside the frame: ink, so a square (unmasked) launcher shows a dark corner rather than background
  return ic
if __name__ == '__main__':
  ic = build()
  for lang in ('en', 'ko', 'ja', 'es', 'zh-TW'):
    ic.resize((512, 512), Image.LANCZOS).convert('RGB').save(os.path.join(ROOT, 'docs/design/brand', 'icon-512-%s.png' % lang))
  for p in glob.glob(os.path.join(ROOT, 'app/src/main/res/mipmap*/ic_launcher.png')):
    sz = Image.open(p).size[0]; ic.resize((sz, sz), Image.LANCZOS).save(p)
  if len(sys.argv) > 1: ic.save(os.path.join(sys.argv[1], 'icon-1024.png'))
