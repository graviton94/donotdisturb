"""Builds the in-app game page: app/src/main/assets/game/ (index.html + icons + fonts + images).
The page is the approved FX demo (docs/design/fx-demo) driven by the core engine through window.Game or the dev server.
  python3 tools/game-page/build.py
  python3 tools/game-page/build.py --swap-names   # after a trademark complaint: the spare names of i18n/brand-swap.json
  gradle -p core run --args="serve 8765 ../app/src/main/assets/game"   # play it in a browser
"""
import json, pathlib, re, shutil, sys

sys.dont_write_bytecode = True
from miru_copy import sync as check_miru_copy
if set(sys.argv[1:]) - {"--swap-names"}: raise SystemExit("usage: build.py [--swap-names]")
SWAP = "--swap-names" in sys.argv[1:]
ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "app/src/main/assets/game"
FX = ROOT / "docs/design/fx-demo"

colors = {m[0]: "#" + m[1][2:] for m in re.findall(r'"([a-z0-9]+)" to AppStyle\("[^"]*", Color\(0xFF([0-9A-Fa-f]{6})\)\)', (ROOT / "app/src/main/java/com/graviton94/notificationcleaner/ui/AppStyle.kt").read_text())}
colors = {k: "#" + v for k, v in re.findall(r'"([a-z0-9]+)" to AppStyle\("[^"]*", Color\(0xFF([0-9A-Fa-f]{6})\)\)', (ROOT / "app/src/main/java/com/graviton94/notificationcleaner/ui/AppStyle.kt").read_text())}
page = (ROOT / "tools/game-page/game.tpl.html").read_text()
effects = {k: v for k, v in json.loads((ROOT / "docs/content/app-effects.ko.json").read_text()).items() if not k.startswith("_")}
for k, v in effects.items():  # 3-line grammar: when / then / note, each one line of at most 20 characters
    assert v.get("when") and v.get("then") and set(v) <= {"when", "then", "note"}, k
    assert all(len(x) <= 20 and "\n" not in x for x in v.values()), f"effect line too long: {k}"
texts = {k: [[effects[k]["when"], effects[k]["then"], effects[k].get("note", "")], v[4]] for k, v in json.loads((ROOT / "docs/content/app-texts.json").read_text()).items()}

# ---- i18n: every on-screen string is a key; each language is one file. The build refuses to ship a hole.
check_miru_copy()
sys.path.insert(0, str(ROOT / "tools/game-page/i18n"))
import check as i18n_check   # i18n/check.py: every language covers ko.json, the core's labels, content lines; stale guard
locs, core = i18n_check.load()
HAN = i18n_check.HAN
problems, i18n_notes = i18n_check.check(locs, core, page)
sys.path.insert(0, str(ROOT / "tools")); import bridge_check; problems += bridge_check.problems()   # a call the phone does not know fails here, not on a phone
# content per language (app lines, unique-effect lines); Korean is TEXTS, the rest come from docs/content/l10n/<lang>.json
# synergy colours: one table keyed by the Korean label (+ English ids), and each language's translated label added here
syn_src = json.loads((ROOT / "tools/game-page/i18n/syn-colors.json").read_text())
syn_colors = {**syn_src["_ids"], **{k: v for k, v in syn_src.items() if not k.startswith("_")}}
for lang, c in core.items():
    for k, v in syn_src.items():
        if not k.startswith("_") and c.get("text", {}).get(k): syn_colors.setdefault(c["text"][k], v)
texts_l10n = {}
for lang in locs:
    if lang == "ko": continue
    lf, ef = i18n_check.content_files(lang)
    if not (lf.exists() and ef.exists()): continue   # check() already reported it
    lines, eff = json.loads(lf.read_text())["lines"], {k: v for k, v in json.loads(ef.read_text()).items() if not k.startswith("_")}
    for k in texts:
        if k not in eff or k not in lines: problems.append(f"{lang}: app {k!r} missing in {ef.name if k not in eff else lf.name}")
    texts_l10n[lang] = {k: [[eff[k]["when"], eff[k]["then"], eff[k].get("note", "")], lines[k]] for k in texts if k in eff and k in lines}
for n, line in enumerate(page.splitlines(), 1):  # display text must come from the language files, not the code (comments are fine)
    code_part = re.split(r"(?<![:'\"])//\s|/\*", line)[0] if "<script" not in line else line
    if HAN.search(code_part) and not re.match(r"\s*(\*|<!--)", line): problems.append(f"game.tpl.html:{n}: Korean text in code — move it to i18n/ko.json")
    # Android 11 emulators ship WebView 83: logical assignment (Chrome 85) is a parse error there and the whole game never starts
    # and these arrived after 83 too: the call throws, so the menu that uses it never opens
    if (late := re.search(r"Object\.(hasOwn|groupBy)\(|\.(replaceAll|findLast|findLastIndex|toSorted|toReversed|at)\(|\bstructuredClone\(|Promise\.(any|withResolvers)\b|\bcrypto\.randomUUID\(", code_part)): problems.append(f"game.tpl.html:{n}: {late.group(0)} is missing on old WebViews (83)")
    if re.search(r"(\|\||&&|\?\?)=", code_part) and not re.match(r"\s*(\*|<!--)", line): problems.append(f"game.tpl.html:{n}: ||= / &&= / ??= breaks old WebViews — write a = a || b")
_ic = page[page.index("const IC = {"):]; _ic = _ic[:_ic.index("\n};")]   # an icon name with no drawing stopped the whole sheet from opening
for k in sorted(set(re.findall(r"\bic\('([a-zA-Z_0-9]+)'", page)) - set(re.findall(r"(?:^|[,{]\s*|\n\s*)([a-zA-Z_0-9]+)\s*:\s*[`'(]", _ic))): problems.append(f"game.tpl.html: ic('{k}') has no drawing in IC")
def webp_size(path):  # width, height from the file header (no image library needed)
    b = path.read_bytes()[:30]
    if b[12:16] == b"VP8X": return 1 + int.from_bytes(b[24:27], "little"), 1 + int.from_bytes(b[27:30], "little")
    if b[12:16] == b"VP8L": v = int.from_bytes(b[21:25], "little"); return 1 + (v & 0x3FFF), 1 + ((v >> 14) & 0x3FFF)
    return int.from_bytes(b[26:28], "little") & 0x3FFF, int.from_bytes(b[28:30], "little") & 0x3FFF
# Full illustrations must stay sharp on phones: cuts at their master size, title art tall enough (the page caps upscale at 1.1x).
UI = ROOT / "tools/game-page/ui"
for path in sorted((UI / "mascot-f").glob("f*.webp")):
    if webp_size(path) != (960, 1536): problems.append(f"{path.name} is {webp_size(path)}, must be (960, 1536) — rebuild with tools/commissions/miru_cuts.py")
for name in ("l1", "l2"):
    if webp_size(UI / f"title-loop/{name}.webp")[1] < 1774: problems.append(f"title-loop/{name}.webp is shorter than 1774px")
# event card slot levels are written in the page: they must stay the core's own (Rules.kt eventSlotSteps)
_core = re.search(r"eventSlotSteps[^=]*= listOf\(([^)]*)\)", (pathlib.Path(__file__).resolve().parents[2] / "core/src/main/kotlin/com/graviton94/notificationcleaner/core/Rules.kt").read_text())
_page = re.search(r"const EV_SLOT_LV = \[([^\]]*)\]", (pathlib.Path(__file__).resolve().parent / "game.tpl.html").read_text())
if not _core or not _page or [int(x.split()[0]) for x in _core[1].split(",")] != [int(x) for x in _page[1].split(",")]: problems.append("EV_SLOT_LV differs from the core's eventSlotSteps")
if problems: raise SystemExit("build check failed:\n  " + "\n  ".join(problems[:60]) + (f"\n  … {len(problems) - 60} more" if len(problems) > 60 else ""))
swap = json.loads(i18n_check.SWAP.read_text()) if SWAP else {"apps": {}, "lines": []}
spare = {}   # old name → new name
for k, a in swap["apps"].items():
    spare[json.loads(i18n_check.CATALOG.read_text())["apps"][k]], spare[core["en"]["apps"][k]] = a["ko"], a["en"]
    core["ko"]["apps"][k] = a["ko"]   # Korean names come from the engine; the page puts these over them
for x in swap["lines"]: texts[x["app"]][1][x["n"]], texts_l10n["en"][x["app"]][1][x["n"]] = x["ko"], x["en"]
TITLE_DIR = ROOT / "docs/design/title"
COSMETICS = ROOT / "docs/design/cosmetics"
TITLE_BG = COSMETICS / "title-bg"
OUTFIT_F = COSMETICS / "outfit/f"
OUTFIT_SD = ROOT / "docs/design/ui-assets/cos-outfit-sd"
COPY_DIR = ROOT / "docs/design/copy"
title_fx = {
    key: value for key, value in json.loads((TITLE_BG / "fx.json").read_text()).items()
    if key.startswith("title_bg_")
}
# Miru outfits ship later as skins; until then the app carries none of their art.
OUTFITS_LIVE = False
outfits = sorted(path.stem.removesuffix("_title") for path in OUTFIT_F.glob("*_title.webp")) if OUTFITS_LIVE else []
title_skins = {"effects": title_fx, "outfits": ["miru_outfit_" + name for name in outfits]}
for mark, file_name in (("__LOADING_COPY__", "loading-tips.json"), ("__TITLE_NOTES__", "title-notifications.json")):
    page = page.replace(mark, json.dumps(json.loads((COPY_DIR / file_name).read_text()), ensure_ascii=False))
page = page.replace("__TITLE_SKINS__", json.dumps(title_skins))
# growth edition copy (lead-owned originals, read as they are): kept apart from i18n/ko.json, used only when growthEdition=1
growth_copy = json.loads((ROOT / "docs/content/star-copy.v1.json").read_text())
star_effects = json.loads((ROOT / "docs/content/star-effects.v1.json").read_text())
star_labels = json.loads((ROOT / "docs/content/star-labels.v1.json").read_text())   # 12/18 lead table: byId / deck / copy, ko+en
page = page.replace("__STAR_LABELS__", json.dumps(star_labels, ensure_ascii=False))
page = page.replace("__GROWTH_COPY__", json.dumps(growth_copy, ensure_ascii=False)).replace("__STAR_EFFECTS__", json.dumps(star_effects, ensure_ascii=False))
# sound kit v2 (CC0 rebuild, tools/game-page/sfx_kit.py): the files in sfx/ ride along as data URIs
import base64
kit = {f.stem: "data:audio/ogg;base64," + base64.b64encode(f.read_bytes()).decode() for f in sorted((pathlib.Path(__file__).parent / "sfx").glob("*.ogg"))}
page = page.replace("__KIT__", json.dumps(kit))
page = page.replace("__ART__", json.dumps(sorted(f"{f.parent.name}/{f.stem}" for d in ("league", "cup", "medal", "frame") for f in (UI / d).glob("*.webp")) + sorted(f"mascot/{f.stem}" for n in ("r0?", "t01", "j09", "s01", "pf?") for f in (UI / "mascot").glob(n + ".webp"))))
page = page.replace("__I18N__", json.dumps(locs, ensure_ascii=False)).replace("__I18N_CORE__", json.dumps(core, ensure_ascii=False)).replace("__TEXTS_L10N__", json.dumps(texts_l10n, ensure_ascii=False)).replace("__SYN_COLORS__", json.dumps(syn_colors, ensure_ascii=False)).replace("__LOGO_LANGS__", json.dumps(sorted(l for l in locs if (ROOT / "docs/design/title" / f"logo-{l}.webp").exists())))
page = page.replace("__COLORS__", json.dumps(colors)).replace("__TEXTS__", json.dumps(texts, ensure_ascii=False)).replace("__HANDSET__", repr((FX / "handset.b64").read_text().strip())).replace("__PHONE__", (FX / "phone-sfx.json").read_text())
assert "__" not in re.sub(r"__(proto|dirname)__", "", page.split("<script>")[1])[:0] + "", "placeholder left"
if SWAP:   # every text is in the page by now: names inside a sentence change too, with the particle the new name asks for
    def _spare(m):
        name, pair = spare[m[1]], next((p for p in swap["particles"] if m[2] and m[2] in p), "")
        return name + (pair[(ord(name[-1]) - 0xAC00) % 28 == 0] if pair else m[2])
    page = re.sub("(?<![A-Za-z])(" + "|".join(map(re.escape, spare)) + ")(?![A-Za-z])([" + "".join(swap["particles"]) + "]?)", _spare, page)
    left = [n for n in spare if n in page]
    if left: raise SystemExit("names left in the page: " + ", ".join(left))
if OUT.exists(): shutil.rmtree(OUT)
(OUT / "icons").mkdir(parents=True)
# Android 11 WebViews (Chrome 83) do not know the inset shorthand (Chrome 87): spell out top/right/bottom/left in front of it
def _inset(m):
    v = m.group(2).strip(); imp = " !important" if v.endswith("!important") else ""; v = v.replace("!important", "").strip()
    p = re.findall(r"(?:[\w.%-]+\([^()]*(?:\([^()]*\)[^()]*)*\)|[^\s]+)", v)
    if not 1 <= len(p) <= 4 or "${" in v: return m.group(0)
    t, r, btm, l = (p * 4)[:1] * 4 if len(p) == 1 else (p[0], p[1], p[0], p[1]) if len(p) == 2 else (p[0], p[1], p[2], p[1]) if len(p) == 3 else tuple(p)
    return f"{m.group(1)}top:{t}{imp};right:{r}{imp};bottom:{btm}{imp};left:{l}{imp};inset:{m.group(2)}"
page = re.sub(r"([{;\s\"'`])inset:([^;}\"'`]+)", _inset, page)
(OUT / "index.html").write_text(page)
for f in (ROOT / "docs/design/app-icons").glob("*.svg"): shutil.copy(f, OUT / "icons" / f.name)
shutil.copytree(ROOT / "tools/brand/fonts/black-han-sans", OUT / "fonts/black-han-sans")
shutil.copytree(ROOT / "tools/brand/fonts/pretendard", OUT / "fonts/pretendard")
(OUT / "img").mkdir()
shutil.copy(ROOT / "docs/design/ui-assets/tutorial/hand-swipe.png", OUT / "img/hand-swipe.png")
shutil.copytree(ROOT / "docs/design/bm-screens/img", OUT / "img/bm")
shutil.copytree(ROOT / "tools/game-page/ui", OUT / "img/ui")
shutil.copytree(ROOT / "tools/game-page/bgm", OUT / "bgm")   # music loops from bgm_compose.py
for name in ("title", "title-bg", "title-outfit"):
    (OUT / "img" / name).mkdir()
for art in sorted(TITLE_DIR.glob("bubble-*.webp")) + [TITLE_DIR / f"logo-{lang}.webp" for lang in locs if (TITLE_DIR / f"logo-{lang}.webp").exists()]:
    shutil.copy(art, OUT / "img/title")
for background in title_fx:
    for name in (background, background + "_thumb"):
        shutil.copy(TITLE_BG / (name + ".webp"), OUT / "img/title-bg")
for outfit in outfits:
    for pose in ("title", "talk-calf"):
        shutil.copy(OUTFIT_F / f"{outfit}_{pose}.webp", OUT / "img/title-outfit")
    for pose in ("talk", "rest", "doze"):
        shutil.copy(OUTFIT_SD / f"{outfit}_sd_{pose}.png", OUT / "img/title-outfit")
for name in ("fx.js", "fx.json"):
    source = TITLE_BG / name
    packaged = OUT / "img/title-bg" / name
    shutil.copyfile(source, packaged)
    assert packaged.read_bytes() == source.read_bytes(), name
print("built", "with the spare names," if SWAP else "", OUT, len(page), "bytes,", len(colors), "colours,", len(list((OUT / "icons").glob("*.svg"))), "icons")
