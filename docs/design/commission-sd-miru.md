# SD 미루 발주 (12-26. 12-27에 25장 모두 받아 게임에 넣음. 아래는 나머지 15장의 기록. Z · AB · Y2를 전부 대신함)

예전 발주는 긴 몸 캐릭터 시트와 서로 다른 스티커 4장을 같이 붙이고 자세를 글로만 적어서, 뽑을 때마다 비율과 소품이 달라졌다. 이제 그림마다 자세 그림 한 장이 구도를 정하고, 공통 그림 한 장이 그림체만 정한다.

- 첨부 1: `docs/design/mascot/order-refs/pose-<이름>.png` (1024, 마젠타)
- 첨부 2: `docs/design/mascot/order-refs/miru-style.png` (1254, 회색)
- 자세 그림 다시 만들기: `tools/commissions/miru_refs/build.py`, 이 문서와 보드: `tools/commissions/miru_prompts.py`
- 앞 10장(b01 b02 b03 b06 c07 d01 d02 d04 g07 g09)은 12-27에 받아 게임에 넣음. c10은 어질어질이 잘 안 나와 손선풍기로 바꿈(`miru_refs/fan.py`)
- 받으면 `sd_intake.py`로 짝을 맞춘 뒤 `tools/commissions/import_1227.py`가 `tools/game-page/ui/mascot/<이름>.webp`(480)로 넣는다.
- 게임에서 새로 연결할 것: `spam_ring` → t01, `spam_call` → j09

## 순서

1. 새 대화를 엽니다. 그림 한 장에 새 대화 하나입니다.
2. 그 그림의 **pose 파일**을 먼저, **miru-style.png**를 두 번째로 붙입니다.
3. 프롬프트를 그대로 붙여 넣습니다.
4. 틀어지면 새로 뽑지 말고 아래 고치는 말을 한 번만 보냅니다. 그래도 틀리면 새 대화에서 다시 합니다.

## 틀어졌을 때 고치는 말

- 자세나 크기가 달라졌을 때: `The pose drifted. Go back to attachment 1 and match its outline exactly: same hands, same head tilt, same size and position. Keep the drawing finish.`
- 그림체나 얼굴이 달라졌을 때: `The drawing style drifted. Match attachment 2: same line thickness, same eye shape and shine, same hair and jacket colours. Keep the pose.`
- 반짝이나 소품이 더 생겼을 때: `Remove everything that is not in attachment 1. Change nothing else.`

## 바뀐 1장

### c10 · 손선풍기

쓰임: 피버 끝

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: Phew, hot. Her fist on the right side of the picture holds a small white handheld electric fan with three amber blades next to her face. Exactly one fan. Eyes closed in two relaxed arcs, small round open mouth, one blue sweat drop on her cheek. Her other arm hangs down in front.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

## 다음 14장

### a02 · 저기 봐요

쓰임: 안내 (왼쪽 위 가리킴)

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: She points with one straight index finger to the upper left, arm bent. She looks at us, open smile.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### a03 · 여기예요

쓰임: 손가락 안내 (왼쪽 가리킴)

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: She stretches one arm out and points with one straight index finger to the left edge of the picture. Small round open mouth, both eyes open.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### a04 · 폰 보여 주기

쓰임: 한마디 · 안내

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: The hand on the left side of the picture holds out a white phone, screen toward us, with only one golden bell on the white screen. Open smile.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### a07 · 엄지 척

쓰임: 새 목표 · 구매

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: One big thumbs up on the left side of the picture, close to us. One eye winks, open smile.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### a08 · 고민

쓰임: 미션 · 보조배터리

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: Thinking. One hand on her chin, eyes looking up to the right, small closed mouth. One chunky blue question mark at the right of her head.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### a09 · 알림 왔어요

쓰임: 알림 안내

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: She points with one index finger at a big golden bell with a plain red dot that floats at the upper right. Happy open mouth.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### g04 · 강화 망치

쓰임: 강화 안내 · 성공

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: The hand on the right side of the picture raises a toy hammer with an amber and white head. Her other hand is a fist in front of her chest. Confident grin with teeth. One amber up-arrow at the upper right.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### g06 · 구름 안기

쓰임: 동기화

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: She hugs a puffy white cloud with one blue two-arrow circle on it and rests her cheek on it. Eyes closed in two arcs, small closed smile.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### p01 · 피버 준비

쓰임: 피버 준비

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: The headphones are ON her ears, band over her head. Nothing is around her neck: only the blue sailor collar and the jacket collar show there. One hand holds an ear cup, the other presses a round navy button with a yellow lightning bolt and small flames. Eyes closed in two arcs, big open laugh.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### t01 · 울리는 전화

쓰임: 스팸 전화 벨

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: She holds a dark phone upright with both hands in front of her chest, screen toward us, with one round green call button on it. Two short blue shake lines on each side of the phone. Eyes wide open and curious, small round "oh" mouth.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### j09 · 속았다

쓰임: 스팸인 걸 안 뒤

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: Sulking. The hand on the left side of the picture holds a dark phone away from her, screen toward us, with one round red end-call button on it. Cheeks puffed out, one eye squeezed shut, tight little mouth. One small white puff of steam at the right of her head.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### r01 · 리그 승급

쓰임: 리그 승급

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: She holds a big golden shield with one plain raised bell high above her head. One hand grips the left side of the shield, the other hand grips the right side. The whole shield is above her hair and does not cover it. Eyes closed in two arcs, big open laugh.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### r02 · 추월당함

쓰임: 누가 나를 앞질렀을 때

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: She got overtaken and wants a rematch. One fist raised at the left side of the picture, the other fist in front of her chest. Eyebrows down, cheeks puffed out, one eye squeezed shut, tight little mouth. Funny, not sad.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```

### r03 · 앞지름

쓰임: 내가 앞질렀을 때

```
Redraw attachment 1 as ONE clean finished sticker.

ATTACHMENT 1 (magenta background) decides what is in the picture. Keep the same pose, hands, head tilt, face, props, size and position. Do not add anything and do not change the angle.
ATTACHMENT 2 (grey background) decides only how it is drawn. Copy its line thickness, colours, eye shine, skin and hair shading, ribbons and jacket details. Do not copy its pose, its grin or its grey background.

THE PICTURE: She dashes past to the right and waves back with an open hand on the left side of the picture. Her body leans to the right. Other hand on her chest. Big open smile. Exactly three short cyan speed lines behind her on the left.

Attachment 1 is a rough paste-up. Where it is blurry, jagged, broken or half missing, draw that part whole and clean. Both hair buns, both blue ribbons and both small gold clocks are complete. One pair of white-and-amber headphones around her neck. The bell patch on her sleeve is a plain golden bell with no dot.

FRAME: square, 1024 x 1024. Same margins as attachment 1. Her body ends in one straight horizontal line at the bottom. An even white border goes around the whole sticker. Everything outside it is flat #FF00FF, with no shadow. No sparkles, no letters, no numbers. No pink or purple light on her.
```
