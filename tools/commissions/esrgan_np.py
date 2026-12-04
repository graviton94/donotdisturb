"""Real-ESRGAN (x4plus_anime_6B) inference in plain numpy, no PyTorch needed.

Usage: python3 tools/commissions/esrgan_np.py <weights.pth> <in.png> <out.png> [--scale 2|4]
The weights file is the official RealESRGAN_x4plus_anime_6B.pth (a zip-pickle); it is read without torch.
Colour goes through the network; alpha is resized with Lanczos and sharpened a little so the cut-out edge stays crisp.
Runs on CPU in tiles, so memory stays small. A 360x720 cell takes a few minutes on 4 cores.
"""
import pickle, sys, zipfile
import numpy as np
from numpy.lib.stride_tricks import sliding_window_view
from PIL import Image


# ---- read a torch zip-pickle state dict without torch
class _Storage:
    def __init__(self, dtype): self.dtype = dtype

def _load_pth(path):
    zf = zipfile.ZipFile(path)
    root = zf.namelist()[0].split('/')[0]
    dt = {'FloatStorage': np.float32, 'HalfStorage': np.float16, 'LongStorage': np.int64}

    def rebuild(storage, offset, size, stride, *a):
        key, dtype = storage
        buf = np.frombuffer(zf.read(f'{root}/data/{key}'), dtype=dtype)
        return np.lib.stride_tricks.as_strided(buf[offset:], shape=size, strides=[s * buf.itemsize for s in stride]).copy() if size else buf[offset:offset + 1].copy()

    class U(pickle.Unpickler):
        def find_class(self, mod, name):
            if name == '_rebuild_tensor_v2': return rebuild
            if name.endswith('Storage'): return name
            if name == 'OrderedDict':
                import collections; return collections.OrderedDict
            return super().find_class(mod, name)

        def persistent_load(self, pid):   # ('storage', 'FloatStorage', key, location, numel)
            return (pid[2], dt[pid[1]])

    with zf.open(f'{root}/data.pkl') as f:
        sd = U(f).load()
    return sd.get('params_ema') or sd.get('params') or sd


# ---- layers
def conv(x, w, b):   # x (C,H,W); w (O,C,3,3)
    C, H, W = x.shape
    p = np.pad(x, ((0, 0), (1, 1), (1, 1)))
    cols = sliding_window_view(p, (3, 3), axis=(1, 2))           # C,H,W,3,3
    cols = cols.transpose(1, 2, 0, 3, 4).reshape(H * W, C * 9)   # matches w's (C,3,3) order
    out = cols @ w.reshape(w.shape[0], -1).T + b
    return out.T.reshape(-1, H, W)

def lrelu(x): return np.where(x > 0, x, 0.2 * x)

def up2(x): return x.repeat(2, axis=1).repeat(2, axis=2)


def forward(sd, x):
    L = lambda n: (sd[n + '.weight'], sd[n + '.bias'])
    feat = conv(x, *L('conv_first'))
    body = feat
    nb = len({k.split('.')[1] for k in sd if k.startswith('body.')})
    for i in range(nb):
        rin = body
        for r in (1, 2, 3):
            xs = [body]
            for c in range(1, 6):
                y = conv(np.concatenate(xs), *L(f'body.{i}.rdb{r}.conv{c}'))
                if c < 5: xs.append(lrelu(y))
            body = y * 0.2 + body
        body = body * 0.2 + rin
    feat = feat + conv(body, *L('conv_body'))
    feat = lrelu(conv(up2(feat), *L('conv_up1')))
    feat = lrelu(conv(up2(feat), *L('conv_up2')))
    return conv(lrelu(conv(feat, *L('conv_hr'))), *L('conv_last'))


def upscale(sd, rgb, tile=96, pad=12):
    """rgb float32 (3,H,W) in 0..1 -> (3,4H,4W), tiled with overlap so seams do not show."""
    _, H, W = rgb.shape
    out = np.zeros((3, H * 4, W * 4), np.float32)
    for y0 in range(0, H, tile):
        for x0 in range(0, W, tile):
            y1, x1 = min(H, y0 + tile), min(W, x0 + tile)
            py0, px0, py1, px1 = max(0, y0 - pad), max(0, x0 - pad), min(H, y1 + pad), min(W, x1 + pad)
            o = forward(sd, rgb[:, py0:py1, px0:px1])
            out[:, y0 * 4:y1 * 4, x0 * 4:x1 * 4] = o[:, (y0 - py0) * 4:(y1 - py0) * 4, (x0 - px0) * 4:(x1 - px0) * 4]
            print(f'tile {y0},{x0}', flush=True)
    return np.clip(out, 0, 1)


def run(weights, src, dst, scale=2):
    sd = {k: v.astype(np.float32) for k, v in _load_pth(weights).items()}
    im = Image.open(src).convert('RGBA')
    a = np.asarray(im).astype(np.float32) / 255
    # transparent pixels carry junk colour; pull it towards the nearby figure colour so edges do not get dark fringes
    rgb = a[..., :3] * a[..., 3:4] + (1 - a[..., 3:4]) * np.array([1, 1, 1], np.float32)
    big = upscale(sd, np.ascontiguousarray(rgb.transpose(2, 0, 1)))
    big = Image.fromarray((big.transpose(1, 2, 0) * 255 + .5).astype(np.uint8))
    size = (im.width * scale, im.height * scale)
    big = big.resize(size, Image.LANCZOS)
    al = im.getchannel('A').resize(size, Image.LANCZOS)
    al = Image.fromarray(np.clip((np.asarray(al).astype(np.float32) - 128) * 1.25 + 128, 0, 255).astype(np.uint8))   # firmer edge
    big.putalpha(al)
    big.save(dst)


if __name__ == '__main__':
    args = sys.argv[1:]
    sc = 2
    if '--scale' in args: i = args.index('--scale'); sc = int(args[i + 1]); del args[i:i + 2]
    run(*args, scale=sc)
