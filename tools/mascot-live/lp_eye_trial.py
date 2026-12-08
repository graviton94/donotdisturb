"""Trial: LivePortrait eye retargeting on Miru f11 (result: docs/design/mascot/live/f11-eyes-ai-trial.png).

The face detector (InsightFace, non-commercial weights) is not used: the crop box is fixed by hand.
Setup (outside the repo): git clone https://github.com/KlingAIResearch/LivePortrait lp, CPU torch,
  huggingface KlingTeam/LivePortrait liveportrait/* -> lp/pretrained_weights (MIT)
Run: python lp_eye_trial.py <lp dir> docs/design/ui-assets/mascot-f/f11.webp <out dir> 360 60 480 0.4 0.4,0.2,0.0
  args after out dir: crop x, crop y, crop size (f11.webp px), source eye ratio, target eye ratios
"""
import sys, numpy as np, torch, cv2
from PIL import Image
sys.path.insert(0, sys.argv[1])
from src.config.inference_config import InferenceConfig
from src.live_portrait_wrapper import LivePortraitWrapper
src_path, out = sys.argv[2], sys.argv[3]
cfg = InferenceConfig(flag_force_cpu=True, flag_use_half_precision=False)
lp = LivePortraitWrapper(cfg)
rgba = Image.open(src_path).convert("RGBA"); bg = Image.new("RGBA", rgba.size, "white"); bg.alpha_composite(rgba)
img = np.asarray(bg.convert("RGB"))
X0, Y0, S = int(sys.argv[4]), int(sys.argv[5]), int(sys.argv[6])
crop = img[Y0:Y0+S, X0:X0+S]
x = lp.prepare_source(cv2.resize(crop, (256, 256), interpolation=cv2.INTER_AREA))
f = lp.extract_feature_3d(x); info = lp.get_kp_info(x); kp = lp.transform_keypoint(info)
cs = float(sys.argv[7])
for cd in [float(v) for v in sys.argv[8].split(",")]:
    ratio = torch.tensor([[cs, cs, cd]], dtype=torch.float32)
    kd = kp + lp.retarget_eye(kp, ratio)
    kd = lp.stitching(kp, kd)
    o = lp.parse_output(lp.warp_decode(f, kp, kd)["out"])[0]
    Image.fromarray(o).save(f"{out}/eye_{cd:.2f}.png")
o = lp.parse_output(lp.warp_decode(f, kp, lp.stitching(kp, kp.clone()))["out"])[0]
Image.fromarray(o).save(f"{out}/recon.png")
Image.fromarray(cv2.resize(crop, (512, 512), interpolation=cv2.INTER_AREA)).save(f"{out}/src.png")
print("kp", info["exp"].shape)
