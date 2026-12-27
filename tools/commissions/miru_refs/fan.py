"""pose-c10: she cools herself with a hand fan. Built from the delivered b01 (body) and d02 (closed eyes); python3 fan.py <b01.png> <d02.png> <out.png>"""
import sys, math
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy import ndimage as nd
b = Image.open(sys.argv[1]).convert('RGB'); d = Image.open(sys.argv[2]).convert('RGB'); K = 3; INK = (30, 18, 16)
def figure(im):
    a = np.asarray(im).astype(int); k = np.minimum(a[..., 0], a[..., 2]) - a[..., 1]; lab, _ = nd.label((k > 120)); out = np.isin(lab, np.unique(lab[0])[1:] if lab[0].min() == 0 else np.unique(lab[0])); return ~out
base = b.copy(); a = np.asarray(b).astype(int)
# face: skin over the open eyes and the wide mouth, then her closed eyes from d02 and a small "phew" mouth
skin = Image.new('RGB', b.size, (253, 232, 208)); m = Image.new('L', b.size, 0); q = ImageDraw.Draw(m)
for box in ((512, 462, 664, 594), (746, 408, 880, 556), (664, 562, 808, 704)): q.ellipse(box, fill=255)
base = Image.composite(skin, base, m.filter(ImageFilter.GaussianBlur(4)))
for (x0, y0, x1, y1), (tx, ty) in (((468, 490, 632, 586), (504, 478)), ((722, 440, 834, 500), (748, 458))):
    c = d.crop((x0, y0, x1, y1)); v = np.asarray(c).astype(int).mean(-1); dark = Image.fromarray((np.clip((150 - v) / 60, 0, 1) * 255).astype(np.uint8)); base.paste(c, (tx, ty), dark)
o = Image.new('RGBA', (b.width * K, b.height * K), (0, 0, 0, 0)); g = ImageDraw.Draw(o); s = lambda *p: [tuple(v * K for v in t) for t in p]
def ell(c, r, fill, w=0, ry=None): ry = ry or r; g.ellipse([(c[0] - r) * K, (c[1] - ry) * K, (c[0] + r) * K, (c[1] + ry) * K], fill=fill, outline=INK if w else None, width=w * K)
ell((738, 634), 24, (214, 106, 100), 7, 28)
# the drop on her cheek
g.polygon(s((888, 560), (862, 606), (914, 606)), fill=INK); ell((888, 612), 28, INK); g.polygon(s((888, 578), (872, 608), (904, 608)), fill=(110, 200, 255)); ell((888, 612), 20, (110, 200, 255)); ell((881, 616), 5, (255, 255, 255))
# fan: stick above and below the fist, round guard, three amber blades
C, R = (1010, 470), 138
g.rounded_rectangle([968 * K, 560 * K, 1010 * K, 700 * K], 12 * K, fill=(250, 250, 252), outline=INK, width=9 * K)
ell(C, R, (250, 250, 252), 10); ell(C, R - 24, (196, 232, 255), 6)
for i in range(3):
    t = math.radians(i * 120 - 60); u = [(C[0] + math.cos(t + w) * r, C[1] + math.sin(t + w) * r) for w, r in ((-.12, 20), (-.42, 66), (-.2, 98), (.18, 104), (.46, 84), (.3, 40))]; g.polygon(s(*u), fill=(255, 184, 28)); g.line(s(*u, u[0]), fill=INK, width=6 * K, joint='curve')
ell(C, 24, (28, 100, 236), 7)
fan = o.resize(b.size, Image.LANCZOS)
# the fist stays in front of the stick
fist = Image.new('L', b.size, 0); ImageDraw.Draw(fist).polygon([(900, 690), (912, 650), (930, 634), (975, 628), (1040, 660), (1046, 700), (1040, 830), (900, 830)], fill=255)
pic = base.convert('RGBA'); pic.alpha_composite(fan); hand = np.asarray(base).astype(int); fg = Image.fromarray(((np.asarray(fist) > 0) & (hand.min(-1) < 246) & figure(b)).astype(np.uint8) * 255); pic.paste(base, (0, 0), fg)
sil = figure(b) | (np.asarray(fan)[..., 3] > 128); core = sil & ~(figure(b) & (np.asarray(b).min(-1) > 246) & (nd.distance_transform_edt(figure(b)) < 24)); core &= nd.distance_transform_edt(figure(b)) > 5; core |= np.asarray(fan)[..., 3] > 128
rim = nd.distance_transform_edt(~core) < 22; rim |= figure(b); out = np.asarray(pic.convert('RGB')).copy(); body = figure(b) | (np.asarray(fan)[..., 3] > 128)
out[(~body | ~core) & rim] = 255; out[~rim] = (255, 0, 255); im = Image.fromarray(out)
# same margins as the other poses
ys, xs = np.where(rim); w = max(xs.max() - xs.min(), ys.max() - ys.min()) + 1; f = 1070 / w if w > 1070 else 1
im = im.resize((round(im.width * f),) * 2, Image.LANCZOS); cx = round((xs.min() + xs.max()) / 2 * f); by = round(ys.max() * f); W = Image.new('RGB', (1254, 1254), (255, 0, 255)); W.paste(im, (627 - cx, 1176 - by)); W.resize((1024, 1024), Image.LANCZOS).save(sys.argv[3])
