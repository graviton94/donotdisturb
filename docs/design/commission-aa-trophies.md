# 발주서 AA · 주간전 트로피 6종 (12-23)

기록 화면의 "내 트로피" 선반과 월요일 결과 카드에 써요. 지금은 코드로 그린 임시 그림이에요. **12-27에 들어올 예정**이에요.

- 등수 숫자와 리그 보석은 게임이 위에 그려요. 그래서 컵 앞면과 받침의 타원 칸은 비워 둬요.
- 받으면 6칸으로 잘라 `tools/game-page/ui/cup/c1.webp`~`c6.webp`(192px)에 넣고 `cupArt()`를 바꿔요. 바닥 선을 맞춰야 선반에 앉아요.
- 선반 판과 배경은 코드로 그린 것을 그대로 써요.

| 칸 | 그림 |
|---|---|
| 1 | 1위 컵 (왕관 붙음) |
| 2 | 2위 컵 |
| 3 | 3위 컵 |
| 4 | 10위까지 · 종 메달 |
| 5 | 100위까지 · 꽃 리본 |
| 6 | 참가 · 작은 명패 |

첨부 없음. 새 대화에 붙여 넣어요.

```
Sticker-style mobile game icons. Thick dark ink outline #251A45 (about 5% of icon width), rounded corners, chubby toy-like volume with glossy highlights at the top left. Light from the top left. Rich two-tone fills, clean cel shading, no realistic texture, no noise, no outer glow. No letters, no numbers, no emoji, no real logos. No wings, no feathers, no laurel wreaths, no loose stars or sparkles around the item.

Six prizes for a trophy shelf in a cute phone game about clearing notifications. They stand side by side on one wooden plank and are shown at 66 px high, so use big simple shapes. Every item stands upright and ends in one flat horizontal bottom edge so it can sit on a plank. Every item has ONE empty flat oval plate in pale grey #E9ECF5 on its base or lower part: leave it blank, the game draws a coloured gem there.

Sprite sheet: 3 columns x 2 rows of equal cells, each cell 512x512 px, whole sheet 1536x1024 px.
Row 1, column 1: FIRST PLACE. A big gold trophy cup shaped like an upside-down notification bell with two thick ear handles, gold #FFF0A0 to #E08A00, on a two-step dark purple base #4A3578. A small three-point gold crown sits on the rim. The tallest and richest of the six. The front of the cup is smooth and blank.
Row 1, column 2: SECOND PLACE. The same bell-shaped cup without the crown, slightly shorter, cool silver #FFFFFF to #8794BC, on a one-step dark purple base. The front of the cup is smooth and blank.
Row 1, column 3: THIRD PLACE. The same cup, shorter and rounder, warm copper #FFD9B0 to #A85528, on a one-step dark purple base. The front of the cup is smooth and blank.
Row 2, column 1: TOP TEN. A thick round gold medal with a raised notification bell in the middle, leaning on a small dark purple display stand, a short royal-blue ribbon folded behind it.
Row 2, column 2: TOP HUNDRED. A plump round rosette with eight fat scalloped petals in royal blue and cream, a raised cream check mark in the centre, two short ribbon tails, on a small dark purple display stand.
Row 2, column 3: TOOK PART. A small smooth pebble-shaped plaque in soft lilac #CFC4F2 with a raised simple notification card on it, on a low dark purple base. The smallest and plainest of the six.

ONE image only: a sprite sheet. Draw every item in its own grid cell, in the exact order listed (left to right, top to bottom). Items share the same baseline within a row and keep at least 10% empty margin on every side; items never touch or cross cell borders. Same line weight and lighting for all items. Fill everything outside the items with flat solid #FF00FF magenta (no transparency, no gradient, no shadow on the background). Never use magenta or hot pink inside the items. No grid lines, no cell borders, no labels, no text anywhere.
```
