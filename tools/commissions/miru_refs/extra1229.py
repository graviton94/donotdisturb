"""Pose pictures for the 12-29 order (weekly dungeon + pictures that repeat too often). python3 extra1229.py OUTDIR
Objects are never drawn here: the generator copies a mock-up as it is. DARK grey = the object goes here, LIGHT grey = a missing part of her."""
import sys, os
from build import *
import parts
IMG = R + 'app/src/main/assets/game/img/'
parts.ALL.update(n01=[(66, 185, 117, 272)], g02=[(50, 210, 122, 296), (344, 210, 404, 296)], n08=[(374, 90, 430, 142), (366, 196, 420, 252), (50, 186, 112, 250)],
                 k05=[(66, 206, 122, 276), (352, 206, 410, 272)], n06=[(364, 186, 418, 252)], j06=[(56, 194, 122, 262), (364, 184, 420, 246)])
parts.YB['g04'] = [(340, 143, 460, 262)]; parts.KEEP.pop('g04', None)
DARK = (104, 110, 122); LIGHT = (212, 216, 224, 255); CREAM = LIGHT
_draw = draw
def draw(im, fn):
    e = Image.new('RGBA', im.size); a = np.asarray(_draw(e, fn)).copy(); near = np.abs(a[..., :3].astype(int) - np.array(LIGHT[:3])).sum(-1) < 40
    a[~near, :3] = DARK; o = im.copy(); o.alpha_composite(Image.fromarray(a, 'RGBA')); return o
SKIN = (255, 230, 212, 255)

def prop(path, w, ang=0):
    im = Image.open(IMG + path).convert('RGBA'); im = im.crop(im.getchannel('A').getbbox()); im = im.resize((round(w), round(im.height * w / im.width)), Image.LANCZOS)
    return im.rotate(ang, Image.BICUBIC, expand=True)
def put(im, p, cx, cy): p = Image.composite(Image.new('RGBA', p.size, DARK + (255,)), Image.new('RGBA', p.size), p.getchannel('A').point(lambda v: 255 if v > 100 else 0)); o = im.copy(); L = Image.new('RGBA', im.size); L.paste(p, (round(cx - p.width / 2), round(cy - p.height / 2))); o.alpha_composite(L); return o
def hands(o, src, polys, old=None):   # old: the colour of what she held before, which must not come back with the fingers
    blur = .8
    a = Image.new('L', (480, 480), 0); d = ImageDraw.Draw(a)
    for p in polys: d.polygon(p, fill=255)
    a = a.filter(ImageFilter.GaussianBlur(blur)); al = np.minimum(np.asarray(a), np.asarray(src.getchannel('A'))).copy()
    if old: al[N.binary_dilation(old(*[np.asarray(src)[..., i].astype(int) for i in range(3)]), iterations=2)] = 0
    o.paste(src, (0, 0), Image.fromarray(al)); return o
def wipe(im, polys):
    a = np.asarray(im).copy(); m = Image.new('L', (480, 480), 0); d = ImageDraw.Draw(m)
    for p in polys: d.polygon(p, fill=255)
    a[np.asarray(m) > 0, 3] = 0; return Image.fromarray(a, 'RGBA')
def flagpole(d, P, k, a, b, w, col=(196, 128, 60, 255)):
    d.line(P(a, b), fill=INK, width=int((w + 7) * k)); d.line(P(a, b), fill=col, width=int(w * k))

def v01():
    s = body('n01')
    def f(d, P, k):
        rr(d, P, 247, 332, 190, 134, 10, (255, 246, 224, 255), 5, k)
        x, y = 182, 378
        st = [(x, y)]
        for i in range(4): st += [(x + i * 27, y - 17 * (i + 1)), (x + (i + 1) * 27, y - 17 * (i + 1))]
        st += [(x + 108, y)]; poly(d, P, st, (96, 160, 255, 255), 3.5, k)
        flagpole(d, P, k, (276, 312), (276, 284), 3); poly(d, P, [(278, 284), (304, 292), (278, 301)], (255, 190, 30, 255), 3, k)
        for cx in (300, 312): q = P((cx - 3, 340), (cx + 3, 346)); d.ellipse([*q[0], *q[1]], fill=(255, 190, 30, 255))
    o = draw(s, f)
    return hands(o, s, [[(120, 312), (150, 300), (176, 306), (178, 372), (150, 392), (120, 380)], [(318, 300), (350, 300), (372, 320), (368, 384), (330, 384), (316, 360)]])
def recol(im, box, test, col=CREAM):
    a = np.asarray(im).copy(); r, g, b = [a[..., i].astype(int) for i in range(3)]; m = np.zeros(a.shape[:2], bool); m[box[1]:box[3], box[0]:box[2]] = True
    m &= N.binary_dilation(test(r, g, b) & m, iterations=4); a[m, :3] = col[:3]; return Image.fromarray(a, 'RGBA')
def fistpole(s, fn, hand):
    return hands(draw(s, fn), s, [hand])
G4 = [(340, 262), (352, 246), (372, 246), (396, 262), (398, 300), (386, 318), (342, 312)]
def g4(): return draw(wipe(body('g04'), [[(343, 14), (440, 14), (440, 142), (352, 142)], [(338, 312), (366, 312), (362, 336), (338, 332)]]), lambda d, P, k: d.polygon(P((336, 304), (368, 304), (364, 338), (336, 334)), fill=LIGHT))
def v02():
    def f(d, P, k):
        flagpole(d, P, k, (357, 308), (386, 40), 8); poly(d, P, bez([(384, 48), (412, 32), (436, 66), (468, 50), (464, 76), (462, 100), (458, 130), (430, 146), (404, 108), (375, 126), (378, 100), (381, 76), (384, 48)]), (255, 190, 30, 255), 5, k)
        q = P((379, 28), (395, 44)); d.ellipse([*q[0], *q[1]], fill=(255, 220, 90, 255), outline=INK, width=int(4 * k)); bell(d, P, 422, 88, 17, k, (255, 244, 214, 255))
    return fistpole(g4(), f, G4)
def v03():
    s = g4()
    A = math.radians(-14); c = (369, 276); R2 = lambda x, y: (c[0] + x * math.cos(A) - y * math.sin(A), c[1] + x * math.sin(A) + y * math.cos(A))
    def f(d, P, k):
        flagpole(d, P, k, R2(-66, 0), R2(76, 0), 11, (190, 200, 214, 255))
        for x, h, col in ((-46, 84, (40, 112, 240, 255)), (-64, 56, (255, 190, 30, 255)), (54, 84, (40, 112, 240, 255)), (72, 56, (255, 190, 30, 255))):
            rr(d, P, *R2(x, 0), 20, h, 7, col, 4.5, k, -14)
    return fistpole(s, f, G4)
def v04(): return body('g11')   # the plaster and the drop are words only
def v05():
    s = body('g02'); o = s
    for x, y, a in ((226, 284, 12), (300, 284, -10), (263, 278, 0)): o = put(o, prop('bm/currency-backup.webp', 56, a), x, y)
    return hands(o, s, [[(142, 300), (178, 286), (190, 330), (346, 330), (354, 288), (374, 306), (366, 336), (330, 346), (330, 402), (184, 402), (184, 346), (150, 340)]])
def v06():
    s = body('n08'); q0 = recol(s, (150, 262, 340, 416), lambda r, g, b: (r > 150) & (g < 110) & (b < 110))
    def f(d, P, k):
        q = P((178, 280), (308, 412)); d.rounded_rectangle([*q[0], *q[1]], 20 * k, fill=CREAM)
    o = put(draw(q0, f), prop('ui/piece.webp', 166), 243, 346)
    return hands(o, s, [[(112, 322), (160, 318), (206, 330), (212, 362), (204, 384), (170, 384), (120, 400)], [(272, 336), (286, 322), (330, 324), (360, 360), (346, 400), (302, 384), (276, 372)]], lambda r, g, b: (r > 130) & (g < 110) & (b < 110) & (r > g + 60))
def v07():
    s = body('k05')
    def f(d, P, k):
        q = P((198, 262), (304, 418)); d.rounded_rectangle([*q[0], *q[1]], 16 * k, fill=CREAM)
    o = put(draw(s, f), prop('bm/currency-data.webp', 142), 250, 340)
    return hands(o, s, [[(150, 336), (184, 328), (212, 338), (214, 364), (208, 384), (150, 396)], [(264, 346), (284, 340), (312, 350), (344, 384), (318, 404), (272, 390)]], lambda r, g, b: (g > r + 50) & (g > b + 50))
def u01():
    s = wipe(body('k06'), [[(60, 262), (84, 220), (124, 214), (130, 300), (92, 296), (66, 290)]])
    def f(d, P, k):
        d.polygon(P((124, 214), (180, 226), (198, 246), (178, 304), (120, 306)), fill=LIGHT)
        poly(d, P, [(118, 296), (164, 282), (172, 316), (126, 326)], (250, 250, 252, 255), 4.5, k)
        poly(d, P, [(124, 294), (30, 214), (12, 352), (128, 328)], (255, 190, 30, 255), 5, k)
        E2 = [(21 + 13 * math.cos(t / 10 * 2 * math.pi) - 9 * math.sin(t / 10 * 2 * math.pi), 283 + 71 * math.sin(t / 10 * 2 * math.pi)) for t in range(10)]; poly(d, P, E2, (255, 244, 214, 255), 5, k)
    return hands(draw(s, f), s, [[(102, 312), (120, 292), (160, 296), (186, 318), (184, 372), (120, 372), (104, 340)]])
def u02():
    s = face(g4(), load('b02'), (-16, 22), (172, 158, 338, 270)); p = prop('ui/fx/party-popper.webp', 126, 6)
    o = put(s, p, 392, 214)
    return hands(o, s, [G4])
def u03():
    s = body('j04')
    def f(d, P, k):
        for p in ([(110, 296), (134, 258), (156, 288), (146, 314), (114, 316)], [(322, 286), (340, 256), (362, 270), (376, 304), (356, 318), (330, 312)]): d.polygon(P(*p), fill=LIGHT)
        q = P((190, 266), (298, 412)); d.rounded_rectangle([*q[0], *q[1]], 16 * k, fill=CREAM)
    o = put(draw(s, f), prop('ui/set/set_firewall.webp', 128), 243, 338)
    return hands(o, s, [[(150, 324), (176, 314), (204, 322), (212, 344), (208, 366), (160, 384)], [(276, 330), (288, 316), (312, 316), (330, 340), (322, 380), (280, 366)]], lambda r, g, b: (r > 170) & (g > 120) & (b < 110))
def u04():
    s = body('j06')
    def f(d, P, k):
        rr(d, P, 252, 342, 138, 150, 12, (255, 250, 236, 255), 5, k, 2); rr(d, P, 244, 338, 138, 150, 12, (40, 112, 240, 255), 5, k, 2)
        d.line(P((190, 268), (186, 408)), fill=INK, width=int(4 * k))
        poly(d, P, [(254 + (38 if i % 2 == 0 else 17) * math.sin(math.pi * i / 5), 336 - (38 if i % 2 == 0 else 17) * math.cos(math.pi * i / 5)) for i in range(10)], (255, 200, 40, 255), 4.5, k)
    return hands(draw(s, f), s, [[(120, 330), (164, 328), (204, 336), (210, 356), (204, 386), (160, 396), (124, 396)], [(284, 344), (300, 334), (330, 344), (360, 384), (330, 400), (292, 390)]], lambda r, g, b: b > r + 50)
def u05():
    s = body('n06')
    def f(d, P, k):
        rr(d, P, 243, 332, 104, 146, 16, (250, 250, 252, 255), 5, k); rr(d, P, 243, 332, 86, 122, 8, (206, 226, 255, 255), 2.5, k)
        for i, c in enumerate(((40, 112, 240, 255), (255, 190, 30, 255), (60, 200, 90, 255))): rr(d, P, 243, 294 + i * 36, 74, 26, 9, c, 3.5, k)
    return hands(draw(s, f), s, [[(150, 332), (190, 328), (204, 334), (206, 384), (196, 394), (150, 396)], [(282, 334), (292, 328), (326, 330), (336, 394), (292, 394), (281, 384)]])
if __name__ == '__main__':
    out = sys.argv[1]; os.makedirs(out, exist_ok=True); L = 'v01 v02 v03 v04 v05 v06 v07 u01 u02 u03 u04 u05'.split(); W = Image.new('RGB', (2000, 1500))
    for i, n in enumerate(L):
        im = finish(globals()[n]()); im.save(f'{out}/pose-{n}.png', optimize=True); W.paste(im.resize((500, 500), Image.LANCZOS), (i % 4 * 500, i // 4 * 500)); ImageDraw.Draw(W).text((i % 4 * 500 + 6, i // 4 * 500 + 4), n, fill='black')
    W.save(out + '/look.png')
