#!/usr/bin/env python3
"""Miru order of 12-29: 7 for the weekly dungeon, 5 for pictures that repeat too often.
Writes docs/design/commission-sd-miru-1229.md and the board part given as argument."""
import html, pathlib, sys
from miru_prompts import prompt, FIX, STEPS, ROOT
V = [
    ('v01', '탑 지도', '던전 첫 안내', 'She holds a wide cream sheet of paper with both hands in front of her chest. On the paper is one simple blue staircase going up to the right with one small golden flag on its top step. Nothing else on the paper, no dots. Both eyes open, happy open mouth.'),
    ('v02', '층 정복 깃발', '던전 층 성공 · 새 최고 층', 'The hand on the right side of the picture holds up a wooden pole with one big golden flag. The flag flies to the right and has one plain cream bell on it. Her other hand is a fist in front of her chest. Proud grin with teeth. The fist holds only the pole: remove the short yellow stick below the fist.'),
    ('v03', '아령 들기', '던전 힘이 모자랄 때 (더 키우고 도전)', 'Training hard to get stronger. The fist on the right side of the picture lifts one short toy dumbbell, blue and amber plates on both ends of a grey bar. Her other hand is a fist in front of her chest. Eyebrows down, both eyes open, grin with clenched teeth, one blue sweat drop on the side of her face. The fist holds only the dumbbell: remove the short yellow stick below the fist.'),
    ('v04', '반창고', '던전에서 못 이겼을 때', 'A little tired after a fall, but fine. She rests her chin on her folded arms. One plain beige sticking plaster lies on her hair above her forehead. Both eyes open, small sheepish smile. One blue sweat drop at the upper right of her head.'),
    ('v05', '파일 상자', '파일 던전 보상', 'She carries an open brown cardboard box with both hands. Three chunky blue file icons, each with one white round arrow, stick out of the box. The files stay below her chin and do not cover her face. Both eyes open, happy open mouth.'),
    ('v06', '큰 조각', '조각 던전 보상', 'She hugs one huge purple faceted gem with both hands in front of her chest. The gem has one white shine. Eyes closed in two arcs, open smile. Behind the gem there is only her cream jacket: nothing red anywhere.'),
    ('v07', '데이터 막대', '데이터 던전 보상', 'She holds one big chunky block of four green bars that rise from left to right, like a signal-strength sign, with both hands in front of her chest. Eyes closed in two arcs, open smile. Behind the bars there is only her cream jacket and blue bow, no white panel.'),
]
U = [
    ('u01', '확성기', '주간전 시작 안내 (지금 j04를 여섯 곳에서 같이 씀)', 'The hand on the left side of the picture holds a big amber megaphone by its short white grip. The wide open end points to the left edge of the picture. One eye winks, happy open mouth. The hair beside her face behind the megaphone is complete.'),
    ('u02', '폭죽', '큰 연쇄 · 목표 달성 (지금 b06을 여섯 곳에서 같이 씀)', 'The fist on the right side of the picture holds one red-and-gold striped party popper that points up to the right. Exactly three small paper pieces, one blue, one green, one amber, fly out above it. Her other hand is a fist in front of her chest. Eyes closed in two arcs, big open laugh.'),
    ('u03', '초록 방패', '스팸 필터 안내 (지금 c06을 일곱 곳에서 같이 씀)', 'She holds one chunky green shield with one white lightning bolt on it with both hands in front of her chest. Both eyes open with a star shine, confident grin with teeth. Behind the shield there is only her cream jacket. The hair on both sides of the shield is whole, with no flat patches.'),
    ('u04', '기록 앨범', '앨범 · 최고 기록 (지금 b09를 일곱, n02를 여덟 곳에서 같이 씀)', 'She holds one thick closed blue album with one big golden star on its cover with both hands in front of her chest. Cream pages show along its right and bottom edge. Both eyes open with a star shine, happy open mouth.'),
    ('u05', '알림창 보여 주기', '쌓기·밀기 배우기 (지금 a04를 여덟 곳에서 같이 씀)', 'She holds one white phone upright with both hands in front of her chest, screen toward us. On the pale blue screen are exactly three plain rounded bars from top to bottom: blue, amber, green. Both eyes open, happy open mouth.'),
]
GROUPS = [('주간 던전 7장', '던전 화면은 지금 다른 화면 그림을 빌려 쓰고 있습니다. 이 묶음을 먼저 부탁드립니다. 포인트 던전 보상은 있는 그림(포인트 주머니)을 그대로 씁니다.', V),
          ('겹치는 그림 나누기 5장', '같은 그림이 여섯에서 여덟 곳에 나오는 것부터 나눕니다.', U)]
e = html.escape
def board():
    n = sum(len(g[2]) for g in GROUPS)
    out = [f'<div class="card" style="margin-bottom:14px;border-color:var(--amber)"><div class="top"><span class="tag wait">발주</span><h3>SD 미루 {n}장 (12-29)</h3></div><p>지난 25장과 같은 방법입니다. 받은 그림은 이 세션에 붙여 주시면 잘라서 넣습니다.</p>'
           '<div class="attach" style="margin-top:12px"><img src="img/miru-style-thumb.webp" alt="회색 배경 위의 미루 한 명"><div><p style="margin:0 0 8px"><b>miru-style.png</b><br>모든 장에 두 번째로 붙이는 그림체 기준</p><button class="btn dlbtn" data-file="miru-style.png">원본 PNG 받기</button><span class="dl-msg" style="margin-left:10px;color:var(--mute);font-size:14px"></span></div></div>'
           '<ol style="margin:0 0 12px;padding-left:20px">' + ''.join(f'<li>{s}</li>' for s in STEPS) + '</ol></div>',
           '<div class="card" style="margin-bottom:14px"><div class="top"><h3>틀어졌을 때 고치는 말</h3></div>' + ''.join(f'<p style="margin-top:10px"><b>{k}</b></p><pre>{e(v)}</pre>' for k, v in FIX) + '</div>']
    for t, note, items in GROUPS:
        out.append(f'<h3 style="margin:22px 0 4px">{t}</h3><p class="sub" style="margin-bottom:12px">{note}</p>')
        for i, ko, use, pose in items:
            out.append(f'<div class="card" style="margin-bottom:14px"><div class="attach" style="margin-bottom:0"><img loading="lazy" src="img/pose-{i}-thumb.webp" alt="{ko} 자세 그림"><div><div class="top"><h3>{i} · {ko}</h3></div><p>{use}</p>'
                       f'<p style="margin:10px 0"><button class="btn dlbtn" data-file="pose-{i}.png">pose-{i}.png 받기</button><span class="dl-msg" style="margin-left:10px;color:var(--mute);font-size:14px"></span></p>'
                       f'<p style="margin:0 0 8px"><button class="btn ghost" data-cp="{i}">프롬프트 복사</button></p><details><summary>프롬프트 보기</summary><pre id="p-{i}">{e(prompt(i, pose))}</pre></details></div></div></div>')
    return '\n'.join(out)
def doc():
    out = ['# SD 미루 추가 발주 12장 (12-29, 열려 있음)', '', '주간 던전 7장과, 같은 그림이 여섯에서 여덟 곳에 나오는 것을 나누는 5장. 방법은 `commission-sd-miru.md`와 같다.', '',
           '- 첨부 1: `docs/design/mascot/order-refs/pose-<이름>.png`, 첨부 2: `docs/design/mascot/order-refs/miru-style.png`', '- 자세 그림: `tools/commissions/miru_refs/extra1229.py`, 이 문서와 보드: `tools/commissions/miru_prompts_1229.py`',
           '- 받으면 연결할 자리: v01 던전 첫 안내(r01), v02 성공·새 최고 층(c12·b08), v03 힘이 모자랄 때(r02), v04 못 이겼을 때(r02), v05~v07 재화별 보상(d01·d02), u01 주간전 안내(j04), u02 큰 연쇄·목표(b06), u03 스팸 필터(c06), u04 앨범·최고 기록(b09·n02), u05 쌓기·밀기 배우기(a04)', '', '## 틀어졌을 때 고치는 말', ''] + [f'- {k}: `{v}`' for k, v in FIX]
    for t, _, items in GROUPS:
        out += ['', f'## {t}']
        for i, ko, use, pose in items: out += ['', f'### {i} · {ko}', '', f'쓰임: {use}', '', '```', prompt(i, pose), '```']
    return '\n'.join(out) + '\n'
if __name__ == '__main__':
    for g in GROUPS:
        for i, *_ in g[2]: assert (ROOT / f'docs/design/mascot/order-refs/pose-{i}.png').exists(), i
    (ROOT / 'docs/design/commission-sd-miru-1229.md').write_text(doc(), encoding='utf-8')
    if len(sys.argv) > 1: pathlib.Path(sys.argv[1]).write_text(board(), encoding='utf-8')
