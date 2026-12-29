#!/usr/bin/env python3
"""Miru order of 12-29: 7 for the weekly dungeon, 5 for pictures that repeat too often.
Writes docs/design/commission-sd-miru-1229.md and the board part given as argument."""
import html, pathlib, sys
from miru_prompts import ROOT
# id, name, where used, what she does (face and hands), the object to design, marks around her
V = [
    ('v01', '탑 지도', '던전 첫 안내', 'She shows us a map with both hands in front of her chest. Both eyes open, happy open mouth.', 'an unrolled treasure map on thick cream paper. The top and bottom edges curl, the paper has two soft folds. On it a small round stone tower with a blue roof and a golden flag, and a short stair that winds up around it. A blue ribbon hangs from one corner.', ''),
    ('v02', '층 정복 깃발', '던전 층 성공 · 새 최고 층', 'She raises a victory flag with the hand on the right side of the picture, the other hand is a fist in front of her chest. Proud grin with teeth.', 'a golden cloth flag that waves in the wind with deep folds and a darker shadow side, a thin cream hem, one embossed bell in the middle, on a round wooden pole with a ball on top. The pole passes through her fist and ends just below it.', ''),
    ('v03', '아령 들기', '던전 힘이 모자랄 때 (더 키우고 도전)', 'She trains to get stronger and lifts a dumbbell with the hand on the right side of the picture, the other hand is a fist in front of her chest. Eyebrows pulled down, both eyes open, clenched-teeth grin, cheeks a little red.', 'a chunky toy dumbbell seen slightly from the side, so the round fronts of the thick royal-blue plates show, amber rings on the plates, a shiny steel bar inside her fist.', 'One blue sweat drop on her temple.'),
    ('v04', '반창고', '던전에서 못 이겼을 때', 'She fell, but she is fine. She rests her chin on her folded arms exactly as in attachment 1. Both eyes open, small sheepish smile.', 'one small beige sticking plaster with a cream pad in its middle, stuck on her cheek on the left side of the picture. It follows the round shape of the cheek.', 'One blue sweat drop beside her head at the upper right.'),
    ('v05', '파일 상자', '파일 던전 보상', 'She carries an open brown cardboard box with both hands. Both eyes open, happy open mouth. The box stays below her chin.', 'three thick glossy blue file cards with a folded corner and one white round arrow each. They stand in the box at different heights and angles, one behind the other, and their lower ends are hidden inside the box.', ''),
    ('v06', '큰 조각', '조각 던전 보상', 'She hugs a gem as big as her chest with both hands. Eyes closed in two arcs, open smile.', 'one huge purple cut gem with clear facets, light violet on top, deep purple below, with a bright white glint and a soft violet reflection on her fingers.', ''),
    ('v07', '데이터 막대', '데이터 던전 보상', 'She hugs a big signal-strength block with both hands. Eyes closed in two arcs, open smile.', 'four fat glossy green bars side by side that rise from left to right, joined on one base like a toy. Each bar is a rounded block with a visible top face and side face, light green on top, deep green below.', ''),
]
U = [
    ('u01', '확성기', '주간전 시작 안내 (지금 j04를 여섯 곳에서 같이 씀)', 'She holds a megaphone up with the hand on the left side of the picture and calls everyone. One eye winks, happy open mouth.', 'a chunky amber megaphone with a cream rim around its wide opening, a dark inside, a white grip in her fist and a small blue ribbon on the grip. The opening points to the left edge of the picture and a little toward us.', ''),
    ('u02', '폭죽', '큰 연쇄 · 목표 달성 (지금 b06을 여섯 곳에서 같이 씀)', 'She pops a party popper with the hand on the right side of the picture, the other hand is a fist in front of her chest. Eyes closed in two arcs, big open laugh.', 'a round paper party popper with spiral red and gold stripes, tilted to the upper right, open at the wide end.', 'Two curly paper streamers, one blue and one amber, and three small paper pieces burst out of it.'),
    ('u03', '초록 방패', '스팸 필터 안내 (지금 c06을 일곱 곳에서 같이 씀)', 'She stands guard and holds a shield with both hands in front of her chest. Both eyes open with a star shine, confident grin with teeth.', 'a thick, slightly domed green shield with a raised light-green rim and one raised white lightning bolt in the middle, light green at the top, deep green at the bottom.', ''),
    ('u04', '기록 앨범', '앨범 · 최고 기록 (지금 b09를 일곱, n02를 여덟 곳에서 같이 씀)', 'She proudly shows a closed album with both hands in front of her chest. Both eyes open with a star shine, happy open mouth.', 'a thick royal-blue album seen slightly from the side, so its spine and cream pages show, with a padded cover, gold metal corners, one raised golden star and an amber ribbon bookmark hanging out below.', ''),
    ('u05', '알림창 보여 주기', '쌓기·밀기 배우기 (지금 a04를 여덟 곳에서 같이 씀)', 'She holds a phone upright with both hands in front of her chest, screen toward us. Both eyes open, happy open mouth.', 'a white rounded phone with a visible thick edge and a shiny pale-blue screen. On the screen are three rounded notification cards from top to bottom, blue, amber and green, each with a small white circle at its left end and nothing else.', ''),
]


def order(i, does, thing, marks):
    grey = '' if i == 'v04' else f"""
The flat grey areas in attachment 1 are EMPTY HOLES, not things. No grey may be left in your picture.
- Dark grey = where the object goes. It shows only the place and the rough size. Do NOT trace its outline. Design the object yourself.
- Light grey = a missing part of her. Draw her cream jacket, hair or cuff there so that it continues naturally.
"""
    return f"""Draw ONE finished sticker of this girl.

ATTACHMENT 1 (magenta background) gives her pose: hands, head tilt, face, size and position. Keep those. It is an unfinished paste-up, not the design.
ATTACHMENT 2 (grey background) gives the finish. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.
{grey}
WHAT SHE DOES: {does}

THE {'EXTRA DETAIL' if i == 'v04' else 'OBJECT'}, designed new by you: {thing}
It must look like the same artist drew it together with her: rounded, thick, toy-like volume seen in slight perspective, a dark outline as thick as the outline of her jacket, two-step shading with a clear shadow side, one glossy highlight, and a soft shadow where it touches her. {'' if i == 'v04' else 'Her fingers wrap around it and overlap it. '}A flat, clip-art or icon look is wrong.
{('MARKS: ' + marks) if marks else 'MARKS: none.'} Nothing else is added.

HER: both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot. Where attachment 1 is blurry, jagged or cut, draw that part whole and clean.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her{' except the small reflection on her fingers' if i == 'v06' else ''}."""


FIX = [
    ('물건이 납작하거나 회색 모양을 그대로 따라 그렸을 때', 'The object still looks like a flat placeholder. Redraw only the object from scratch with real thickness, slight perspective, two-step shading and a glossy highlight, in the same finish as her jacket. Do not follow the grey shape. Keep her exactly as she is.'),
    ('회색이 남았을 때', 'There is still flat grey left from the paste-up. Replace every grey area with her jacket, hair or the object. Change nothing else.'),
    ('자세나 크기가 달라졌을 때', 'Her pose drifted. Go back to attachment 1 and match her: same hands, same head tilt, same size and position. Keep the object and the drawing finish.'),
    ('그림체나 얼굴이 달라졌을 때', 'The drawing style drifted. Match attachment 2: same line thickness, same eye shape and shine, same hair and jacket colours. Keep the pose.'),
]
GROUPS = [('주간 던전 7장', '던전 화면은 지금 다른 화면 그림을 빌려 쓰고 있습니다. 이 묶음을 먼저 부탁드립니다. 포인트 던전 보상은 있는 그림(포인트 주머니)을 그대로 씁니다.', V),
          ('겹치는 그림 나누기 5장', '같은 그림이 여섯에서 여덟 곳에 나오는 것부터 나눕니다.', U)]
STEPS = ['새 대화를 엽니다. 그림 한 장에 새 대화 하나입니다.', '그 그림의 <b>pose2 파일</b>을 먼저, <b>miru-style.png</b>를 두 번째로 붙입니다. 예전에 받은 pose 파일은 쓰지 마세요.', '프롬프트를 그대로 붙여 넣습니다.', '틀어지면 아래 고치는 말을 한 번만 보냅니다. 그래도 틀리면 새 대화에서 다시 합니다.']
e = html.escape
def board():
    n = sum(len(g[2]) for g in GROUPS)
    out = [f'<div class="card" style="margin-bottom:14px;border-color:var(--amber)"><div class="top"><span class="tag wait">발주</span><h3>SD 미루 {n}장 (12-29)</h3></div><p><b>첨부 그림과 프롬프트를 새로 바꿨습니다.</b> 회색은 물건이 들어갈 자리만 알려 주는 표시입니다. 물건은 새로 디자인해서 그리게 했습니다. 받은 그림은 세션에 붙여 주시면 잘라서 넣습니다.</p>'
           '<div class="attach" style="margin-top:12px"><img src="img/miru-style-thumb.webp" alt="회색 배경 위의 미루 한 명"><div><p style="margin:0 0 8px"><b>miru-style.png</b><br>모든 장에 두 번째로 붙이는 그림체 기준</p><button class="btn dlbtn" data-file="miru-style.png">원본 PNG 받기</button><span class="dl-msg" style="margin-left:10px;color:var(--mute);font-size:14px"></span></div></div>'
           '<ol style="margin:0 0 12px;padding-left:20px">' + ''.join(f'<li>{s}</li>' for s in STEPS) + '</ol></div>',
           '<div class="card" style="margin-bottom:14px"><div class="top"><h3>틀어졌을 때 고치는 말</h3></div>' + ''.join(f'<p style="margin-top:10px"><b>{k}</b></p><pre>{e(v)}</pre>' for k, v in FIX) + '</div>']
    for t, note, items in GROUPS:
        out.append(f'<h3 style="margin:22px 0 4px">{t}</h3><p class="sub" style="margin-bottom:12px">{note}</p>')
        for i, ko, use, does, thing, marks in items:
            out.append(f'<div class="card" style="margin-bottom:14px"><div class="attach" style="margin-bottom:0"><img loading="lazy" src="img/pose2-{i}-thumb.webp" alt="{ko} 자세 그림"><div><div class="top"><h3>{i} · {ko}</h3></div><p>{use}</p>'
                       f'<p style="margin:10px 0"><button class="btn dlbtn" data-file="pose2-{i}.png">pose2-{i}.png 받기</button><span class="dl-msg" style="margin-left:10px;color:var(--mute);font-size:14px"></span></p>'
                       f'<p style="margin:0 0 8px"><button class="btn ghost" data-cp="{i}">프롬프트 복사</button></p><details><summary>프롬프트 보기</summary><pre id="p-{i}">{e(order(i, does, thing, marks))}</pre></details></div></div></div>')
    return '\n'.join(out)
def doc():
    out = ['# SD 미루 추가 발주 12장 (12-29, 열려 있음)', '', '주간 던전 7장과, 같은 그림이 여섯에서 여덟 곳에 나오는 것을 나누는 5장. 첨부 그림의 물건은 회색 자리 표시로만 둔다. 임시로 그린 물건을 넣으면 생성기가 그대로 베낀다(12-29 JY 지적).', '',
           '- 첨부 1: `docs/design/mascot/order-refs/pose-<이름>.png`, 첨부 2: `docs/design/mascot/order-refs/miru-style.png`', '- 자세 그림: `tools/commissions/miru_refs/extra1229.py`, 이 문서와 보드: `tools/commissions/miru_prompts_1229.py`',
           '- 받으면 연결할 자리: v01 던전 첫 안내(r01), v02 성공·새 최고 층(c12·b08), v03 힘이 모자랄 때(r02), v04 못 이겼을 때(r02), v05~v07 재화별 보상(d01·d02), u01 주간전 안내(j04), u02 큰 연쇄·목표(b06), u03 스팸 필터(c06), u04 앨범·최고 기록(b09·n02), u05 쌓기·밀기 배우기(a04)', '', '## 틀어졌을 때 고치는 말', ''] + [f'- {k}: `{v}`' for k, v in FIX]
    for t, _, items in GROUPS:
        out += ['', f'## {t}']
        for i, ko, use, does, thing, marks in items: out += ['', f'### {i} · {ko}', '', f'쓰임: {use}', '', '```', order(i, does, thing, marks), '```']
    return '\n'.join(out) + '\n'
if __name__ == '__main__':
    for g in GROUPS:
        for i, *_ in g[2]: assert (ROOT / f'docs/design/mascot/order-refs/pose-{i}.png').exists(), i
    (ROOT / 'docs/design/commission-sd-miru-1229.md').write_text(doc(), encoding='utf-8')
    if len(sys.argv) > 1: pathlib.Path(sys.argv[1]).write_text(board(), encoding='utf-8')
