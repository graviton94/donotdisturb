"""Write docs/design/mascot/ART-MAP.md: every Miru picture the game shows and the moment it is shown.

Read straight from the game template, the onboarding table and the loading tips, so the map cannot drift
from the app. Run it after changing which picture a moment uses:  python3 tools/game-page/art_map.py
"""
import json
import pathlib
import re
from collections import defaultdict

ROOT = pathlib.Path(__file__).resolve().parents[2]
TPL = (ROOT / "tools/game-page/game.tpl.html").read_text(encoding="utf-8")
KO = json.loads((ROOT / "tools/game-page/i18n/ko.json").read_text(encoding="utf-8"))
TIPS = json.loads((ROOT / "docs/design/copy/loading-tips.json").read_text(encoding="utf-8"))
UI = ROOT / "tools/game-page/ui"
OUT = ROOT / "docs/design/mascot/ART-MAP.md"
ART = r"[a-i]\d\d"
SIDES = {"l": "좌", "r": "우", "c": "중"}


def table(name):
    """A one-line `const NAME = {key: 'id', ...}` object from the template."""
    body = re.search(rf"const {name} = (\{{.*?\}});", TPL, re.S).group(1)
    return dict(re.findall(rf"[\"']?(\w+)[\"']?\s*:\s*[\"']({ART}|f\d\d)[\"']", body))


def line(key):
    """First Korean line for a Miru key, so the map reads as moments rather than code names."""
    text = KO.get("miru_" + key) or KO.get("onb_" + key) or KO.get(key) or ""
    return text.split("|")[0].replace("\n", " ")[:40]


uses = defaultdict(list)   # picture id -> [(where, key, words)]

full, side = table("MIRU_F"), table("MIRU_F_SIDE")
vn_full = set(re.findall(r"'(\w+)'", re.search(r"const VN_FULL = new Set\(\[(.*?)\]\)", TPL).group(1)))
for key, art in full.items():
    uses[art].append(("대화 장면" if key in vn_full else "대화 장면(예비)", key, line(key)))
for key, art, pos in re.findall(r"\['(\w+)', \$t\('onb_\w+'\), '(f\d\d)', '(\w)'", TPL):
    uses[art].append((f"온보딩 ({SIDES[pos]})", key, line(key)))

for name, where in (("SD_ART", "기능 열림 한마디"), ("SD_PREFER", "기능 열림 한마디"),
                    ("ONB_STICKERS", "온보딩 스티커"), ("DOCK_HINT", "도크 버튼 안내")):
    for key, art in table(name).items():
        if (where, key) not in {(w, k) for w, k, _ in uses[art]}:
            uses[art].append((where, key, line(key)))
for tip in TIPS:
    uses[tip["sd"]].append(("로딩 화면", tip["id"], tip["ko"][:40]))

# direct calls: miruSay('b09', 'best'), ternaries of several stickers, and literal <img src="img/ui/mascot/g01.webp">
func = ""
for n, text in enumerate(TPL.splitlines(), 1):
    func = (re.search(r"^\s*(?:async )?function (\w+)", text) or [None, func])[1]
    if re.search(r"const (MIRU_F|SD_ART|SD_PREFER|ONB_STICKERS|DOCK_HINT|ONB_PAGES)\b", text):
        continue
    if not re.search(r"miruSay\(|mascot/|wornSd\(", text):
        continue
    arts = set(re.findall(rf"'({ART})'", text)) | set(re.findall(rf"mascot/({ART})\.webp", text))
    keys = [k for k in re.findall(r"'([a-z][a-z0-9_]{2,})'", text) if "miru_" + k in KO]
    for art in arts:
        uses[art].append(("플레이 중", ", ".join(dict.fromkeys(keys)) or f"{func}()", line(keys[0]) if keys else ""))


def files(folder):
    return sorted(p.stem for p in (UI / folder).glob("*.webp"))


out = ["# 미루 그림 사용처", "",
       "앱이 어느 순간에 어느 그림을 보여 주는지 한 장에 모았다. `python3 tools/game-page/art_map.py`가 게임 코드에서 뽑아 쓴다. 손으로 고치지 말 것.",
       "",
       "- 대화 컷: 앱 `img/ui/mascot-f/<id>.webp`. 자리(좌·중·우)는 컷마다 고정이다. 규칙은 `persona.md`.",
       "- SD 스티커: 앱 `img/ui/mascot/<id>.webp`. 플레이 중에는 SD, 게임을 멈추고 마주 보면 대화 컷.",
       "- `대화 장면`은 지금 대화 화면을 띄우는 순간(`VN_FULL`)이다. `대화 장면(예비)`는 컷이 정해져 있지만 지금은 SD 한마디나 그 화면 안내로 대신한다.",
       "", "## 타이틀", "",
       "- `title_v3`: 타이틀 화면 미루. 코드로 살짝 위아래로 움직인다.", ""]


def section(title, ids):
    out.extend([f"## {title}", "", "| 그림 | 어디서 | 키 | 대사 |", "|---|---|---|---|"])
    for art in ids:
        rows = uses.get(art) or [("—", "안 씀", "")]
        label = art + (f" ({SIDES[side[art]]})" if art in side else "")
        for i, (where, key, words) in enumerate(rows):
            out.append(f"| {label if i == 0 else ''} | {where} | `{key}` | {words} |")
    out.append("")


section("대화 컷", [f for f in files("mascot-f") if f.startswith("f")])
section("SD 스티커", files("mascot"))
unused = [a for a in files("mascot") if a not in uses]
out.append(f"앱에 있지만 아무 데서도 안 쓰는 SD: {', '.join(unused) or '없음'}")
missing = sorted(a for a in uses if a not in files("mascot") + files("mascot-f"))
out.append(f"코드가 부르는데 파일이 없는 그림: {', '.join(missing) or '없음'}")
OUT.write_text("\n".join(out) + "\n", encoding="utf-8")
print(OUT.relative_to(ROOT), "unused:", len(unused), "missing:", missing)
