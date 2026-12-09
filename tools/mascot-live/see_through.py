"""Split the Live2D base art into layers with see-through (shitagaki-lab), via its Hugging Face demo.

The demo runs on a ZeroGPU; anonymous quota is too small, so HF_TOKEN (read-only) must be set.
Usage:  python tools/mascot-live/see_through.py [--resolution 1280] [--seed 42]
Output: docs/design/mascot/live/live2d/see-through/  (layered PSD + layer PNGs + input)
"""
import argparse, json, os, shutil, sys
from pathlib import Path
import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).parent))
import live_kit as kit

ROOT = Path(__file__).resolve().parents[2]
BASE_X2 = ROOT / 'docs/design/mascot/live/live2d/x2/base.webp'
OUT = ROOT / 'docs/design/mascot/live/live2d/see-through'
SPACE = '24yearsold/see-through-demo'


def keyed_input(dst: Path) -> Path:
    """the x2 base with its green background keyed out to alpha"""
    rgb = cv2.cvtColor(cv2.imread(str(BASE_X2)), cv2.COLOR_BGR2RGB)
    rgba = kit.keyed(rgb).clip(0, 255).astype(np.uint8)
    cv2.imwrite(str(dst), cv2.cvtColor(rgba, cv2.COLOR_RGBA2BGRA))
    return dst


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--resolution', type=int, default=1280)
    ap.add_argument('--seed', type=int, default=42)
    args = ap.parse_args()
    if not os.environ.get('HF_TOKEN'):
        sys.exit('HF_TOKEN is not set: the demo refuses anonymous runs')
    from gradio_client import Client, handle_file

    OUT.mkdir(parents=True, exist_ok=True)
    src = keyed_input(OUT / 'input.png')
    client = Client(SPACE, token=os.environ['HF_TOKEN'])
    psd, layers = client.predict(handle_file(str(src)), args.resolution, args.seed, True, api_name='/inference')
    shutil.copy(psd, OUT / 'miru.psd')
    names = []
    for i, item in enumerate(layers):
        name = f"{i:02d}_{(item.get('caption') or 'layer').replace('/', '-')}.png"
        shutil.copy(item['image'], OUT / name)
        names.append(name)
    (OUT / 'layers.json').write_text(json.dumps(
        {'space': SPACE, 'resolution': args.resolution, 'seed': args.seed, 'layers': names}, indent=1))
    print(f'{len(names)} layers -> {OUT}')


if __name__ == '__main__':
    main()
