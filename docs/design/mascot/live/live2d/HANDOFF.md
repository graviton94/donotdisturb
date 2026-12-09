# Live2D mascot: handoff

## Decision (user, latest)
- The parts-sheet assembly (AI redraws per part) is dropped: it looked unlike the base and unappealing.
- New route: split the chosen base art (`base.png`, x2 in `x2/base.webp`) into layers with
  **see-through** (shitagaki-lab/see-through, SIGGRAPH 2026): up to 23 semantic layers, hidden areas
  inpainted, depth map, layered PSD. Then rig those layers (deformers, params, physics) ourselves.
- Ming-Image (inclusionAI) needs an 80 GB GPU: not usable here.
- Rigging references from see-through's README: StretchyStudio (PSD auto-rig in browser),
  Anime2.5DRig (VTuber-style rig from PSD).

## How to run
- This container has no GPU; the see-through HF demo (ZeroGPU) is used. Anonymous quota is exhausted,
  so the user put a read-only `HF_TOKEN` in the environment variables (visible from a new session).
- Host `24yearsold-see-through-demo.hf.space` is already allowed.
- `pip install gradio_client` then `python tools/mascot-live/see_through.py` (resolution 1280, seed 42,
  left/right split on). Output goes to `see-through/`.
- Also needs `pip install opencv-python-headless numpy` (cv2 is not preinstalled).
- 2026-12-09 run: the HF_TOKEN account's free ZeroGPU quota was too low (the demo asks for 180 s per
  call, 131 s were left; reset in ~24 h). `see-through/input.png` (keyed x2 base) is ready.
  Options: retry after the reset, use an HF PRO account (40 min/day), or duplicate the Space onto a
  paid GPU.

## Next
1. Check every layer at full size (dark + magenta backgrounds); list bad splits before rigging.
2. Rig: warp/rotation deformer tree, Cubism-style params (AngleX/Y/Z, EyeOpen/Smile, EyeBall,
   MouthOpen/Form, Body, Breath, hair/ribbon/clock physics), own WebGL runtime for the game page.
3. Head motion video (blink, gaze, mouth, tilt, hair sway) + full-size stills for the user.
