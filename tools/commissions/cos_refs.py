"""Layout reference images for the cosmetics commissions (docs/design/commissions.json cos-*).
Usage: python3 tools/commissions/cos_refs.py  ->  docs/design/cosmetics/refs/*.png
Title backgrounds: rough colour block-in + dashed outlines of the areas the title UI covers (keep plain).
Outfits: the existing on-model poses placed exactly where each cell should hold the new outfit (pose and scale only)."""
import pathlib
from PIL import Image, ImageDraw, ImageFilter
R = pathlib.Path(__file__).resolve().parents[2]; OUT = R / 'docs/design/cosmetics/refs'; OUT.mkdir(parents=True, exist_ok=True)
F = R / 'docs/design/ui-assets/mascot-f'; SD = R / 'tools/game-page/ui/mascot'
MAG = (255, 0, 255)
W, H = 1080, 1920

def grad(top, bot, h=H):
    im = Image.new('RGB', (W, h)); d = ImageDraw.Draw(im)
    for y in range(h):
        t = y / (h - 1); d.line([(0, y), (W, y)], fill=tuple(int(a + (b - a) * t) for a, b in zip(top, bot)))
    return im

def dashed(d, box, r=40, col=(255, 255, 255), w=6, dash=28):
    x0, y0, x1, y1 = box
    for x in range(x0 + r, x1 - r, dash * 2):
        d.line([(x, y0), (min(x + dash, x1 - r), y0)], col, w); d.line([(x, y1), (min(x + dash, x1 - r), y1)], col, w)
    for y in range(y0 + r, y1 - r, dash * 2):
        d.line([(x0, y), (x0, min(y + dash, y1 - r))], col, w); d.line([(x1, y), (x1, min(y + dash, y1 - r))], col, w)
    for cx, cy, a in ((x0 + r, y0 + r, 180), (x1 - r, y0 + r, 270), (x1 - r, y1 - r, 0), (x0 + r, y1 - r, 90)):
        d.arc([cx - r, cy - r, cx + r, cy + r], a, a + 90, col, w)

def zones(im):
    """Dashed outlines only: logo/clock band (top 30%), mascot stand area (centre, 45-92%), slide-to-start strip (bottom)."""
    d = ImageDraw.Draw(im)
    dashed(d, (150, 150, 930, 560))                 # status bar + clock-style logo + date
    dashed(d, (324, 860, 756, 1766), r=120)        # full-body mascot (about 44% of the height, 40% of the width)
    dashed(d, (300, 1790, 780, 1880), r=45)        # slide to start
    return im

def soft(im, layer):
    return Image.alpha_composite(im.convert('RGBA'), layer.filter(ImageFilter.GaussianBlur(2))).convert('RGB')

def bus_stop():
    im = grad((196, 222, 245), (236, 244, 252)); L = Image.new('RGBA', (W, H)); d = ImageDraw.Draw(L)
    d.rectangle([0, 1250, W, H], (244, 249, 255)); d.ellipse([-300, 1150, 700, 1400], (235, 243, 252))
    d.rectangle([20, 980, 300, 1290], (210, 232, 245, 200), (120, 140, 160), 8)          # glass shelter, left side
    d.rectangle([10, 950, 320, 990], (140, 160, 180)); d.rectangle([40, 1010, 160, 1070], (255, 150, 60))  # roof + orange LED board
    d.line([(950, 700), (950, 1300)], (120, 140, 160), 12); d.ellipse([900, 640, 1000, 740], (140, 160, 180))  # stop pole, right
    for x, y in ((90, 300), (980, 420), (60, 760), (1010, 900), (500, 120), (860, 1500), (200, 1600)):
        d.ellipse([x - 9, y - 9, x + 9, y + 9], (255, 255, 255, 230))
    return zones(soft(im, L))

def window_desk():
    im = grad((248, 236, 214), (226, 206, 180)); L = Image.new('RGBA', (W, H)); d = ImageDraw.Draw(L)
    d.rectangle([60, 120, 1020, 1180], (205, 226, 240)); d.rectangle([60, 120, 1020, 1180], None, (190, 160, 125), 26)
    d.line([(540, 120), (540, 1180)], (190, 160, 125), 18)
    for i in range(0, 960, 60):                                                            # frost on the window edges
        d.ellipse([60 + i - 30, 100, 60 + i + 30, 170], (250, 252, 255, 200)); d.ellipse([60 + i - 30, 1130, 60 + i + 30, 1200], (250, 252, 255, 200))
    d.polygon([(60, 900), (300, 820), (540, 900), (780, 830), (1020, 880), (1020, 1180), (60, 1180)], (240, 246, 252))  # snowy rooftops
    d.rectangle([0, 1300, W, H], (196, 150, 110)); d.rectangle([0, 1300, W, 1330], (170, 125, 90))  # desk top
    d.rounded_rectangle([60, 1380, 220, 1560], 20, (255, 255, 255)); d.arc([190, 1420, 270, 1510], 270, 90, (255, 255, 255), 16)  # mug, left
    for k in range(3): d.arc([90 + k * 40, 1250, 150 + k * 40, 1370], 200, 340, (255, 255, 255, 160), 6)  # steam
    d.rectangle([860, 1400, 1040, 1440], (255, 200, 90)); d.rectangle([880, 1450, 1050, 1480], (120, 170, 230))  # stationery, right
    return zones(soft(im, L))

def walkway():
    im = grad((168, 214, 246), (236, 246, 236)); L = Image.new('RGBA', (W, H)); d = ImageDraw.Draw(L)
    d.ellipse([-200, 900, 600, 1200], (150, 200, 140)); d.ellipse([500, 880, 1300, 1180], (160, 208, 150))  # far hills
    d.rectangle([0, 1100, W, H], (214, 206, 186)); d.polygon([(380, 1100), (700, 1100), (1080, H), (0, H)], (232, 226, 210))  # path
    for x in range(-20, 360, 70): d.line([(x, 1080), (x, 1300)], (150, 120, 90), 10)
    d.line([(-20, 1120), (360, 1120)], (150, 120, 90), 12)                                  # railing left
    for x in (40, 130, 220, 300): d.ellipse([x, 1300, x + 40, 1330], (150, 220, 90))         # sprouts
    for b in ((60, 1500, 260, 1560), (820, 1420, 1040, 1480), (760, 1700, 980, 1770)): d.ellipse(b, (180, 220, 245, 230))  # puddles
    return zones(soft(im, L))

def rooftop():
    im = grad((170, 184, 204), (214, 222, 232)); L = Image.new('RGBA', (W, H)); d = ImageDraw.Draw(L)
    d.ellipse([600, 180, 1100, 480], (250, 240, 210, 140))                                 # light breaking through
    for x, h in ((0, 700), (160, 820), (330, 760), (720, 840), (880, 720), (980, 900)): d.rectangle([x, h, x + 140, 1200], (150, 160, 178))
    d.rectangle([0, 1200, W, H], (176, 180, 188)); d.line([(0, 1200), (W, 1200)], (140, 146, 156), 10)
    for x in range(0, W, 90): d.line([(x, 1100), (x, 1200)], (110, 118, 130), 8)
    d.line([(0, 1100), (W, 1100)], (230, 236, 244), 8)                                      # wet railing highlight
    d.polygon([(860, 1180), (1000, 1100), (1010, 1120), (880, 1210)], (90, 140, 210)); d.line([(990, 1110), (1040, 1260)], (60, 60, 70), 8)  # half-folded umbrella, right
    for b in ((40, 1500, 280, 1550), (780, 1640, 1040, 1700)): d.ellipse(b, (196, 204, 216))  # puddles
    return zones(soft(im, L))

for name, fn in (('title_bg_winter_bus_stop', bus_stop), ('title_bg_winter_window_desk', window_desk), ('title_bg_thaw_walkway', walkway), ('title_bg_rainy_rooftop', rooftop)):
    fn().save(OUT / f'{name}.png')

def cell(fid):
    return Image.open(F / f'{fid}.webp').convert('RGBA').resize((512, 1024), Image.LANCZOS)
for k in ('winter_knit', 'winter_post', 'raincoat', 'thaw_commute'):
    sh = Image.new('RGBA', (1024, 1024), MAG + (255,))
    sh.alpha_composite(cell('f26'), (0, 0)); sh.alpha_composite(cell('f00'), (512, 0))
    sh.convert('RGB').save(OUT / f'outfit_{k}.png')
sh = Image.new('RGBA', (1536, 2048), MAG + (255,))
for r in range(4):
    for c, g in enumerate(('a01', 'g11', 'g12')):
        im = Image.open(SD / f'{g}.webp').convert('RGBA').resize((448, 448), Image.LANCZOS); sh.alpha_composite(im, (c * 512 + 32, r * 512 + 32))
sh.convert('RGB').save(OUT / 'outfit_sd.png')
print('ok', sorted(p.name for p in OUT.iterdir()))
