"""Layout reference images for the cosmetics commissions (docs/design/commissions.json cos-*).
Usage: python3 tools/commissions/cos_refs.py  ->  docs/design/cosmetics/refs/*.png
Title backgrounds go out without a reference (12/4: a block-in reference made the results worse).
Outfits: the existing on-model poses placed exactly where each cell should hold the new outfit (pose and scale only)."""
import pathlib
from PIL import Image
R = pathlib.Path(__file__).resolve().parents[2]; OUT = R / 'docs/design/cosmetics/refs'; OUT.mkdir(parents=True, exist_ok=True)
F = R / 'docs/design/ui-assets/mascot-f'; SD = R / 'tools/game-page/ui/mascot'
MAG = (255, 0, 255)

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

# title pose v2 (12/4): each outfit gets its own title pose. Left half = this outfit as delivered (clothes to keep),
# right half = the pose to copy, drawn in the default outfit.
POSE2 = {'winter_knit': 'f22', 'winter_post': 'f51', 'thaw_commute': 'f46', 'raincoat': 'f21'}
COS_F = R / 'docs/design/cosmetics/outfit/f'
for k, fid in POSE2.items():
    sh = Image.new('RGBA', (1024, 1024), MAG + (255,))
    sh.alpha_composite(Image.open(COS_F / f'{k}_title.webp').convert('RGBA').resize((512, 1024), Image.LANCZOS), (0, 0))
    sh.alpha_composite(cell(fid), (512, 0))
    sh.convert('RGB').save(OUT / f'pose2_{k}.png')
print('ok', sorted(p.name for p in OUT.iterdir()))
