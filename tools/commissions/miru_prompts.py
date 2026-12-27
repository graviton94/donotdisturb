#!/usr/bin/env python3
"""Miru orders: one pose picture + one finish picture + one short prompt each.
Writes docs/design/commission-sd-miru.md and the board part given as argument (order-sd.html)."""
import html
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
# id, Korean name, where it is used, what the picture shows, extra line
# in the game since 12-27: b01 b02 b03 b06 c07 d01 d02 d04 g07 g09
FIRST = [
    ('c10', '손선풍기', '피버 끝', 'Phew, hot. Her fist on the right side of the picture holds a small white handheld electric fan with three amber blades next to her face. Exactly one fan. Eyes closed in two relaxed arcs, small round open mouth, one blue sweat drop on her cheek. Her other arm hangs down in front.'),
]
SECOND = [
    ('a02', '저기 봐요', '안내 (왼쪽 위 가리킴)', 'She points with one straight index finger to the upper left, arm bent. She looks at us, open smile.'),
    ('a03', '여기예요', '손가락 안내 (왼쪽 가리킴)', 'She stretches one arm out and points with one straight index finger to the left edge of the picture. Small round open mouth, both eyes open.'),
    ('a04', '폰 보여 주기', '한마디 · 안내', 'The hand on the left side of the picture holds out a white phone, screen toward us, with only one golden bell on the white screen. Open smile.'),
    ('a07', '엄지 척', '새 목표 · 구매', 'One big thumbs up on the left side of the picture, close to us. One eye winks, open smile.'),
    ('a08', '고민', '미션 · 보조배터리', 'Thinking. One hand on her chin, eyes looking up to the right, small closed mouth. One chunky blue question mark at the right of her head.'),
    ('a09', '알림 왔어요', '알림 안내', 'She points with one index finger at a big golden bell with a plain red dot that floats at the upper right. Happy open mouth.'),
    ('g04', '강화 망치', '강화 안내 · 성공', 'The hand on the right side of the picture raises a toy hammer with an amber and white head. Her other hand is a fist in front of her chest. Confident grin with teeth. One amber up-arrow at the upper right.'),
    ('g06', '구름 안기', '동기화', 'She hugs a puffy white cloud with one blue two-arrow circle on it and rests her cheek on it. Eyes closed in two arcs, small closed smile.'),
    ('p01', '피버 준비', '피버 준비', 'The headphones are ON her ears, band over her head. Nothing is around her neck: only the blue sailor collar and the jacket collar show there. One hand holds an ear cup, the other presses a round navy button with a yellow lightning bolt and small flames. Eyes closed in two arcs, big open laugh.'),
    ('t01', '울리는 전화', '스팸 전화 벨', 'She holds a dark phone upright with both hands in front of her chest, screen toward us, with one round green call button on it. Two short blue shake lines on each side of the phone. Eyes wide open and curious, small round "oh" mouth.'),
    ('j09', '속았다', '스팸인 걸 안 뒤', 'Sulking. The hand on the left side of the picture holds a dark phone away from her, screen toward us, with one round red end-call button on it. Cheeks puffed out, one eye squeezed shut, tight little mouth. One small white puff of steam at the right of her head.'),
    ('r01', '리그 승급', '리그 승급', 'She holds a big golden shield with one plain raised bell high above her head. One hand grips the left side of the shield, the other hand grips the right side. The whole shield is above her hair and does not cover it. Eyes closed in two arcs, big open laugh.'),
    ('r02', '추월당함', '누가 나를 앞질렀을 때', 'She got overtaken and wants a rematch. One fist raised at the left side of the picture, the other fist in front of her chest. Eyebrows down, cheeks puffed out, one eye squeezed shut, tight little mouth. Funny, not sad.'),
    ('r03', '앞지름', '내가 앞질렀을 때', 'She dashes past to the right and waves back with an open hand on the left side of the picture. Her body leans to the right. Other hand on her chest. Big open smile. Exactly three short cyan speed lines behind her on the left.'),
]


def prompt(i, pose):
    neck = '' if i == 'p01' else ' One pair of white-and-amber headphones around her neck.'
    return f'''Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: {pose}

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete.{neck} The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.'''


FIX = [
    ('자세나 크기가 달라졌을 때', 'The pose drifted. Go back to attachment 1 and match its outline exactly: same hands, same head tilt, same size and position. Keep the drawing finish.'),
    ('그림체나 얼굴이 달라졌을 때', 'The drawing style drifted. Match attachment 2: same line thickness, same eye shape and shine, same hair and jacket colours. Keep the pose.'),
    ('반짝이나 소품이 더 생겼을 때', 'Remove everything that is not in attachment 1. Change nothing else.'),
]
STEPS = ['새 대화를 엽니다. 그림 한 장에 새 대화 하나입니다.', '그 그림의 <b>pose 파일</b>을 먼저, <b>miru-style.png</b>를 두 번째로 붙입니다.', '프롬프트를 그대로 붙여 넣습니다.', '틀어지면 새로 뽑지 말고 아래 고치는 말을 한 번만 보냅니다. 그래도 틀리면 새 대화에서 다시 합니다.']


def board():
    e = html.escape
    out = ['<div class="card" style="margin-bottom:14px;border-color:var(--amber)"><div class="top"><span class="tag wait">발주</span><h3>SD 미루 남은 15장 (12-27)</h3></div>'
           '<p>앞 10장은 받아서 게임에 넣었습니다. 같은 방법으로 이어 가면 됩니다.</p>'
           '<div class="attach" style="margin-top:12px"><img src="img/miru-style-thumb.webp" alt="회색 배경 위의 미루 한 명"><div><p style="margin:0 0 8px"><b>miru-style.png</b><br>15장 모두에 두 번째로 붙이는 그림체 기준</p><button class="btn dlbtn" data-file="miru-style.png">원본 PNG 받기</button><span class="dl-msg" style="margin-left:10px;color:var(--mute);font-size:14px"></span></div></div>'
           '<ol style="margin:0 0 12px;padding-left:20px">' + ''.join(f'<li>{s}</li>' for s in STEPS) + '</ol></div>']
    out.append('<div class="card" style="margin-bottom:14px"><div class="top"><h3>틀어졌을 때 고치는 말</h3></div>' + ''.join(f'<p style="margin-top:10px"><b>{k}</b></p><pre>{e(v)}</pre>' for k, v in FIX) + '</div>')
    for title, note, items in (('바뀐 1장', '어질어질 대신 손선풍기로 바꿨습니다. 예전 pose-c10.png는 쓰지 말고 새로 받아 주세요.', FIRST), ('다음 14장', '나머지 그림입니다. 순서는 상관없습니다.', SECOND)):
        out.append(f'<h3 style="margin:22px 0 4px">{title}</h3><p class="sub" style="margin-bottom:12px">{note}</p>')
        for i, ko, use, pose in items:
            out.append(f'<div class="card" style="margin-bottom:14px"><div class="attach" style="margin-bottom:0"><img loading="lazy" src="img/pose-{i}-thumb.webp" alt="{ko} 자세 그림"><div><div class="top"><h3>{i} · {ko}</h3></div><p>{use}</p>'
                       f'<p style="margin:10px 0"><button class="btn dlbtn" data-file="pose-{i}.png">pose-{i}.png 받기</button><span class="dl-msg" style="margin-left:10px;color:var(--mute);font-size:14px"></span></p>'
                       f'<p style="margin:0 0 8px"><button class="btn ghost" data-cp="{i}">프롬프트 복사</button></p><details><summary>프롬프트 보기</summary><pre id="p-{i}">{e(prompt(i, pose))}</pre></details></div></div></div>')
    return '\n'.join(out)


def doc():
    out = ['# SD 미루 발주 (12-26. 12-27에 25장 모두 받아 게임에 넣음. 아래는 나머지 15장의 기록. Z · AB · Y2를 전부 대신함)', '',
           '예전 발주는 긴 몸 캐릭터 시트와 서로 다른 스티커 4장을 같이 붙이고 자세를 글로만 적어서, 뽑을 때마다 비율과 소품이 달라졌다. 이제 그림마다 자세 그림 한 장이 구도를 정하고, 공통 그림 한 장이 그림체만 정한다.', '',
           '- 첨부 1: `docs/design/mascot/order-refs/pose-<이름>.png` (1024, 마젠타)', '- 첨부 2: `docs/design/mascot/order-refs/miru-style.png` (1254, 회색)',
           '- 자세 그림 다시 만들기: `tools/commissions/miru_refs/build.py`, 이 문서와 보드: `tools/commissions/miru_prompts.py`',
           '- 앞 10장(b01 b02 b03 b06 c07 d01 d02 d04 g07 g09)은 12-27에 받아 게임에 넣음. c10은 어질어질이 잘 안 나와 손선풍기로 바꿈(`miru_refs/fan.py`)', '- 받으면 `sd_intake.py`로 짝을 맞춘 뒤 `tools/commissions/import_1227.py`가 `tools/game-page/ui/mascot/<이름>.webp`(480)로 넣는다.', '- 게임에서 새로 연결할 것: `spam_ring` → t01, `spam_call` → j09', '', '## 순서', '']
    out += [f'{n}. {s}'.replace('<b>', '**').replace('</b>', '**') for n, s in enumerate(STEPS, 1)] + ['', '## 틀어졌을 때 고치는 말', '']
    for k, v in FIX: out += [f'- {k}: `{v}`']
    for title, items in (('바뀐 1장', FIRST), ('다음 14장', SECOND)):
        out += ['', f'## {title}']
        for i, ko, use, pose in items: out += ['', f'### {i} · {ko}', '', f'쓰임: {use}', '', '```', prompt(i, pose), '```']
    return '\n'.join(out) + '\n'


if __name__ == '__main__':
    for i, *_ in FIRST + SECOND: assert (ROOT / f'docs/design/mascot/order-refs/pose-{i}.png').exists(), i
    (ROOT / 'docs/design/commission-sd-miru.md').write_text(doc(), encoding='utf-8')
    if len(sys.argv) > 1: pathlib.Path(sys.argv[1]).write_text(board(), encoding='utf-8')
    print(len(FIRST) + len(SECOND), 'orders,', len(prompt('c10', FIRST[0][3]).split()), 'words')
