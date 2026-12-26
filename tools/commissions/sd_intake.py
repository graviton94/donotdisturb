"""Takes delivered Miru drawings under any file name, finds which order each one is, and lists what looks wrong.
  python3 tools/commissions/sd_intake.py <delivered dir> <out dir>
Writes <out>/<id>.png (ready for import_1227.py), <out>/check.png (the pose picture beside each drawing) and prints notes."""
import pathlib, shutil, sys
import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage as nd
from scipy.optimize import linear_sum_assignment
REF = pathlib.Path(__file__).resolve().parents[2] / 'docs/design/mascot/order-refs'; S = 64
def look(p):
    """a small square of the figure: where it is, and its colours; plus notes about the file"""
    im = Image.open(p); a = np.asarray(im.convert('RGBA')).astype(float); k = np.minimum(a[..., 0], a[..., 2]) - a[..., 1]
    clear = (a[..., 3] < 16); bg = clear | ((k > 150) & (abs(a[..., 0] - a[..., 2]) < 70)); note = []
    lab, _ = nd.label(bg); ids = np.unique(np.r_[lab[0], lab[-1], lab[:, 0], lab[:, -1]]); out = np.isin(lab, ids[ids > 0]); fig = nd.binary_opening(~out, iterations=2)
    if out.mean() < .1: note.append('no magenta background')
    if min(im.size) < 700: note.append(f'small file {im.size}')
    e = [bool(fig[0].mean() > .01), bool(fig[:, 0].mean() > .01), bool(fig[:, -1].mean() > .01)]
    if any(e): note.append('touches the ' + '/'.join(n for n, v in zip(('top', 'left', 'right'), e) if v) + ' edge')
    ys, xs = np.where(fig)
    if not len(ys): return None, ['empty']
    y0, y1, x0, x1 = ys.min(), ys.max() + 1, xs.min(), xs.max() + 1; n = max(y1 - y0, x1 - x0)
    rgb = np.where(fig[..., None], a[..., :3], 128).astype(np.uint8); c = Image.new('RGB', (n, n), (128,) * 3); c.paste(Image.fromarray(rgb[y0:y1, x0:x1]), ((n - x1 + x0) // 2, n - y1 + y0))
    return np.asarray(c.resize((S, S), Image.BOX)).astype(float) / 255, note
def main():
    src, out = map(pathlib.Path, sys.argv[1:3]); out.mkdir(parents=True, exist_ok=True)
    poses = {p.stem[5:]: look(p)[0] for p in sorted(REF.glob('pose-*.png'))}; names = list(poses)
    files = sorted(p for p in src.iterdir() if p.suffix.lower() in ('.png', '.jpg', '.jpeg', '.webp')); seen = [look(p) for p in files]
    ok = [i for i, (v, _) in enumerate(seen) if v is not None]; cost = np.array([[np.abs(seen[i][0] - poses[n]).mean() for n in names] for i in ok]); pick = {}
    # one drawing per order first; more drawings than orders, or a second try of the same pose, go to their nearest order
    r, c = linear_sum_assignment(cost); near = cost.argmin(1)
    for i, f in enumerate(ok): j = near[i]; pick.setdefault(names[j], []).append((cost[i, j], np.partition(cost[i], 1)[1] - cost[i, j], f))
    rows = []
    for n in names:
        for t, (d, gap, f) in enumerate(sorted(pick.get(n, []))):
            notes = list(seen[f][1]) + (['far from the pose: look at it'] if d > .17 else []) + (['could be another order too'] if gap < .015 else []) + (['second drawing for this order, not used'] if t else [])
            if not t: Image.open(files[f]).save(out / f'{n}.png')
            rows.append((n, files[f], notes)); print(f'{n:4} <- {files[f].name}  d={d:.3f} gap={gap:.3f}', '; '.join(notes))
    print('still missing:', ' '.join(n for n in names if n not in pick) or 'none')
    for i, (v, note) in enumerate(seen):
        if v is None: print('unreadable', files[i].name)
    C = 4; W = Image.new('RGB', (C * 480, ((len(rows) + C - 1) // C) * 260), '#2B3240'); dr = ImageDraw.Draw(W)
    for i, (n, f, notes) in enumerate(rows):
        x, y = i % C * 480, i // C * 260
        for q, p in enumerate((REF / f'pose-{n}.png', f)): W.paste(Image.open(p).convert('RGB').resize((232, 232)), (x + q * 236, y + 22))
        dr.text((x + 4, y + 5), f'{n}  {f.name[:24]}  ' + '; '.join(notes)[:40], fill='#FF8' if notes else '#FFF')
    W.save(out / 'check.png')
main()
