# 발주서 X · 세트·변이·고성급 덱 (12-22)

아이콘 12, 디자인 부품 12, FX 8, SD 4장, 큰 일러스트 1장이에요. 순서는 X1·X2 → X3·X4 → X5. 보드 카드와 같은 내용이에요.

- 판 위에는 별 표시를 새로 넣지 않아요. 판에서는 특수 능력이 발동하는 순간만 보여 줘요.
- 고성급 덱 화면은 아직 `?hsd` 미리보기예요. 사용자 승인 전에는 기본 화면에 넣지 않아요.
- 변이 그림은 개발판(`mutationLinks`)에서만 써요.
- 이미 있어서 뺀 것: 나선(dna-helix-v, dna-swirl), 변이 반짝(mut-sparkle), 방패·왕관·월계관·보석, 별 도는 고리, 일반 폭발.

## 연출에서 쓰는 순서

| 순간 | 흐름 | 쓰는 그림 |
|---|---|---|
| 세트 발동 (실제로 밀었을 때) | 세트 색 캡슐 0.17초 튀어나옴 → X3 발동 빛 1회 → 1.3초 뒤 사라짐 | X1 아이콘, X2 캡슐, X3 1~4 |
| 변이 연결 | 두 가닥이 꼬임 → 육각 파동 → "미디어 연결!" | X1 배지, X3 5~6 |
| ★ 강화 성공 | 빈 별 자리에 별이 박힘 → 테두리가 한 단계 바뀜 (★5는 X4 q04) | X2 1~6, X3 8, X4 q04 |
| 세트 완성 | 앱 연결선이 이어짐 → 네 빛이 모임 → 대표 세트 판에 아이콘이 켜짐 (2단계 첫 완성은 X5) | X2 7·10, X3 7, X4 q02, X5 |
| 한 개만 더 | 대표 세트 판 아래 부족한 앱 칩 + 가끔 q05 | X2 6·9, X4 q05 |

동작 줄이기에서는 움직임 없이 완성된 모습만 짧게 보여 줘요. 박자를 멈추거나 입력을 막지 않아요.

## X1 · 세트·변이 아이콘 12종

세트 4종과 변이를 색과 모양으로 바로 알아보게 해요. 덱 화면과 판의 발동 캡슐이 같은 아이콘을 써요. 지금은 코드로 그린 임시 도형이에요.

받으면: `tools/game-page/ui/set/`

| # | 파일 | 쓰는 곳 | 화면 px |
|---|---|---|---|
| 1 | set_firewall | 방어 세트 | 덱 44 · 캡슐 22 |
| 2 | set_ignition | 점화 세트 | 덱 44 · 캡슐 22 |
| 3 | set_relay | 연쇄 편집 세트 | 덱 44 · 캡슐 22 |
| 4 | set_cascade | 연속 폭발 세트 | 덱 44 · 캡슐 22 |
| 5 | mutation | 변이 대표 | 변이 화면 40 |
| 6 | mut_media | 변이 배지 · 미디어 | 판 20 |
| 7 | mut_daily | 변이 배지 · 생활 | 판 20 |
| 8 | ticket_star | 별 강화권 | 상점·받기 48 |
| 9 | ticket_mutation | 변이 강화권 | 상점·받기 48 |
| 10 | set_combo | 세트 조합 | 덱 34 |
| 11 | set_done | 세트 완성 표시 | 덱 28 |
| 12 | set_slot | 비어 있는 세트 자리 | 덱 34 |

```
Sticker-style mobile game icons. Thick dark ink outline #1A0E06 (about 5% of icon width), rounded corners, hard drop shadow in the same ink colour offset straight down about 4%, no blur. Vertical two-colour gradient fill (light top, rich bottom) plus one glossy highlight at the top left. Light from the top left, slightly chubby bevelled toy-like volume. No realistic texture, no noise, no glow. No letters, numbers, emoji or real logos. Every icon must be recognisable by its silhouette alone at 20-40 px, so use ONE big simple shape each, no tiny details.

Twelve icons for deck sets and app mutations in a cute phone game about clearing notifications.

Sprite sheet: 4 columns x 3 rows of equal cells, each cell 512x512 px, whole sheet 2048x1536 px.
Row 1, column 1: a chunky green shield (#2FBF71 to #14864A) with one small white battery bolt shape in its centre.
Row 1, column 2: one fat red-orange flame (#FF7A4A to #D92E17) with a cream-yellow inner flame.
Row 1, column 3: two blue (#4F97FF to #1F57D6) film frames spliced together diagonally, joined by one white forward arrow.
Row 1, column 4: three gold (#FFC23D to #D98200) starbursts climbing in size from lower left to upper right, overlapping into one silhouette.
Row 2, column 1: one violet (#8B5CF6) and one cyan (#3EE0FF) strand twisted once around each other into a short fat helix.
Row 2, column 2: a violet hexagon badge (#8B5CF6, thin white inner rim) with one big white play triangle.
Row 2, column 3: the same violet hexagon badge with one big white simple sun, eight short fat rays.
Row 2, column 4: a gold admission ticket with notched sides, tilted 10 degrees, one big raised cream star in the middle.
Row 3, column 1: the same ticket shape in violet with cyan edge trim, the twisted two-strand helix from item 5 in the middle.
Row 3, column 2: the green shield of item 1 on the left half and the red-orange flame of item 2 on the right half, fused into one emblem.
Row 3, column 3: a round gold seal medal with a thick white check mark and two short ribbon tails.
Row 3, column 4: an empty rounded-square socket in light grey with a dashed inner rim and a small white plus sign.

ONE image only: a sprite sheet. Draw every item in its own grid cell, in the exact order listed (left to right, top to bottom). Each item is centred in its cell with at least 12% empty margin on every side; items never touch, overlap or cross cell borders. Same scale, line weight and lighting for all items. Fill everything outside the items (and the empty insides of frames and rings) with flat solid #FF00FF magenta (no transparency, no gradient, no shadow on the background). Never use magenta or hot pink inside the items. No grid lines, no cell borders, no labels, no numbers, no text anywhere. Grid: 4 columns × 3 rows, each cell 512×512 px (sheet 2048×1536).
```

## X2 · 고성급 덱 부품 12종 (그레이스케일)

고성급의 화려함은 덱 화면에서만 보여 주기로 했어요. 별 단계가 오를수록 테두리가 달라지고, 색은 코드로 입혀요. 판 위에는 쓰지 않아요.

받으면: `tools/game-page/ui/deckup/`

| # | 파일 | 쓰는 곳 | 화면 px |
|---|---|---|---|
| 1 | frame_s3 | ★3 카드 테두리 | 62×92 |
| 2 | frame_s4 | ★4 카드 테두리 | 62×92 |
| 3 | frame_s5 | ★5 카드 테두리 | 62×92 |
| 4 | star_on | 채워진 별 | 11 |
| 5 | star_off | 빈 별 자리 | 11 |
| 6 | star_next | 다음에 채울 별 | 14 |
| 7 | hero_plate | 대표 세트 판 | 330×64 |
| 8 | caps_plate | 세트 발동 캡슐 | 170×38 |
| 9 | need_chip | 부족한 별 칩 | 90×30 |
| 10 | link_bar | 세트 앱 연결선 | 폭 6 |
| 11 | step_dot | 단계 표시 | 10 |
| 12 | corner_glint | 모서리 빛 | 18 |

```
Flat grayscale UI parts for a phone puzzle game. The game tints every part in code, so draw NO colour at all: white main body (#FFFFFF), soft light-grey shading (#D0D0D0) on the lower half, thin crisp highlights, thin dark-grey outline #4A4A4A about 1.5% of the cell width. Clean vector look, crisp edges, perfectly even line thickness. No texture, no noise, no glow, no drop shadow. No letters, numbers, emoji or logos.

Twelve parts for the deck screen: card frames that grow richer with star rank, plus plates and markers around them. Elegant, light, premium.

Sprite sheet: 4 columns x 3 rows of equal cells, each cell 384x384 px, whole sheet 1536x1152 px.
Row 1, column 1: an empty SQUARE rounded frame filling 80% of the cell, corner radius 20% of the side, line 4% of the side, one tiny diamond stud in the middle of the top edge; edges between the corners perfectly straight and plain so the frame can be stretched.
Row 1, column 2: the same frame with a double line (thick outer, hairline inner) and small folded metal corners.
Row 1, column 3: the same frame, richest version: double line, elegant curled filigree on all four corners and a small winged star ornament on the top centre; the straight edges stay plain and stretchable, no crown.
Row 1, column 4: one plump five-pointed star with rounded tips and one clear highlight, bold simple shape.
Row 2, column 1: the same star shape as an empty shallow socket: grey inside, thin outline.
Row 2, column 2: the same star shape as a dashed outline with a small plus sign in the centre.
Row 2, column 3: a wide rounded banner plate about 4:1, left end holding a big round recessed socket, the rest an empty smooth plate, thin inner rim.
Row 2, column 4: a wide pill about 4.5:1, left end holding a round recessed socket, thick clean outer rim, empty smooth body.
Row 3, column 1: a small pill about 3:1 with a rounded-square socket on its left end, empty body.
Row 3, column 2: one straight horizontal connector bar with a small round ring joint at each end, bar perfectly uniform so it can be stretched.
Row 3, column 3: a small faceted diamond gem seen from the front, bold simple facets.
Row 3, column 4: one thin four-point sparkle with long slim rays.

ONE image only: a sprite sheet. Draw every item in its own grid cell, in the exact order listed (left to right, top to bottom). Each item is centred in its cell with at least 12% empty margin on every side; items never touch, overlap or cross cell borders. Same scale, line weight and lighting for all items. Fill everything outside the items (and the empty insides of frames and rings) with flat solid #FF00FF magenta (no transparency, no gradient, no shadow on the background). Never use magenta or hot pink inside the items. No grid lines, no cell borders, no labels, no numbers, no text anywhere. Grid: 4 columns × 3 rows, each cell 384×384 px (sheet 1536×1152).
```

## X3 · VFX 22 · 세트 발동·변이 연결 빛 8종

세트가 실제로 발동한 순간에만 써요. 세트마다 빛 모양이 달라서 글자를 안 읽어도 구분돼요. 이미 있는 폭발·나선·방패 텍스처와 겹치지 않는 것만 골랐어요. 빛 번짐을 살려야 해서 이 시트만 배경이 검정이에요.

받으면: `docs/design/ui-assets/fx-setplay/`

| # | 파일 | 쓰는 곳 | 화면 px |
|---|---|---|---|
| 1 | fire_guard | 방어 발동 | 160 |
| 2 | fire_ignite | 점화 발동 | 160 |
| 3 | fire_relay | 연쇄 편집 발동 | 180 |
| 4 | fire_cascade | 연속 폭발 발동 | 180 |
| 5 | link_strands | 변이 연결 · 두 가닥 | 60×120 |
| 6 | link_hex | 변이 연결 · 육각 파동 | 120 |
| 7 | set_flare | 세트 완성 큰 빛 | 320 |
| 8 | star_land | 별이 박히는 순간 | 90 |

```
Game VFX texture atlas for a juicy mobile puzzle game. Rendered like a professional VFX texture pack: soft glow falloff, white-hot cores, fine wispy detail, high contrast, crisp at 64-256 px. Draw everything in WHITE and GREYS ONLY (the game tints each piece in code). Background: pure flat black #000000 everywhere (the game uses additive blending). No outlines, no cartoon sticker style, no pixel art, no text, no logos, no frames or borders.

Light bursts for the moment a deck set triggers, and for a mutation link between two apps.

Sprite sheet: 4 columns x 2 rows of equal cells, each cell 384x384 px, whole sheet 1536x768 px.
Row 1, column 1: a shield-shaped shockwave expanding outward: three nested shield outlines, the outer one breaking into light flecks.
Row 1, column 2: a crown of flame tongues shooting upward from a short horizontal line of white-hot light, empty lower half.
Row 1, column 3: a horizontal strip of glowing film frames snapping together in the centre with a bright vertical splice flash.
Row 1, column 4: three bursts in a rising diagonal, small, medium, large, linked by thin arcs of light.
Row 2, column 1: two smooth light strands coming in from the top and the bottom and twisting together into one bright knot in the centre.
Row 2, column 2: a hexagon ring shockwave with crisp edges, a fainter second hexagon behind it and small hexagon chips flying off the corners.
Row 2, column 3: four beams of light meeting from the four corners into one white-hot round core with a thin halo ring.
Row 2, column 4: a five-pointed star-shaped impact flash with a short ring and dust kicked out to both sides.

ONE image only: a sprite sheet. Draw every item in its own grid cell, in the exact order listed (left to right, top to bottom). Each item is centred in its cell with at least 12% empty margin on every side; items never touch, overlap or cross cell borders. Same scale, line weight and lighting for all items. Glow falloff must fade to pure black before the cell border. No grid lines, no cell borders, no labels, no numbers, no text anywhere. Grid: 4 columns × 2 rows, each cell 384×384 px (sheet 1536×768).
```

## X4 · 고성급 덱·변이 SD 4장

축하와 안내 순간에 맞는 표정이 없어서 새로 받아요. 한 장씩 새 대화에서, 위 첨부 두 장을 같이 붙여 주세요.

받으면: `tools/game-page/ui/mascot/q02..q05.webp`

### q02 · 세트 완성 축하

```
Use attachment 1 (character sheet) for the design and attachment 2 (SD style reference) for the chibi proportions, line weight and vinyl-figure rendering. SD chibi Miru, waist-up sticker like the reference, same outfit as the sheet: cream varsity jacket with green trim, blue sailor bow, amber headphones around the neck, blue ribbons with amber alarm-clock ornaments on both hair buns, long pink-to-amber gradient hair. Clean dark-brown line art (#2A1E14), glossy vinyl mini-figure shading, light from the top left. Thick solid white die-cut border around the whole silhouette including props and effect marks. ONE sticker, centred in a 1024×1024 square with 10% margin, flat solid #FF00FF magenta background everywhere outside the white border (also between arms and fingers). No text, no letters, no numbers, no real logos. Do not use magenta or hot pink anywhere inside the sticker. Pose: set complete. She proudly fans out three glossy rounded app tiles (green, blue, gold, each with one simple white shape: shield, forward arrow, starburst) in one hand like a winning hand of cards, all three joined by a thin golden light line; the other hand makes a fist pump beside her cheek. Triumphant open grin, sparkling eyes, a few gold sparkles. The tiles stay below her face and do not cover it.
```

### q03 · 변이 연결 첫 발견

```
Use attachment 1 (character sheet) for the design and attachment 2 (SD style reference) for the chibi proportions, line weight and vinyl-figure rendering. SD chibi Miru, waist-up sticker like the reference, same outfit as the sheet: cream varsity jacket with green trim, blue sailor bow, amber headphones around the neck, blue ribbons with amber alarm-clock ornaments on both hair buns, long pink-to-amber gradient hair. Clean dark-brown line art (#2A1E14), glossy vinyl mini-figure shading, light from the top left. Thick solid white die-cut border around the whole silhouette including props and effect marks. ONE sticker, centred in a 1024×1024 square with 10% margin, flat solid #FF00FF magenta background everywhere outside the white border (also between arms and fingers). No text, no letters, no numbers, no real logos. Do not use magenta or hot pink anywhere inside the sticker. Pose: surprised discovery. In each hand she holds a different rounded app tile (one dark grey with a white square, one red with a white play triangle); a violet #7A4DFF and a cyan #3EE0FF ribbon of light twist together between the two tiles in front of her chest. Eyes wide and shining, small open 'oh!' mouth turning into a smile, eyebrows up, hair lifted slightly by the energy. Soft violet and cyan rim light from the tiles, her face clean and fully visible.
```

### q04 · ★5 달성

```
Use attachment 1 (character sheet) for the design and attachment 2 (SD style reference) for the chibi proportions, line weight and vinyl-figure rendering. SD chibi Miru, waist-up sticker like the reference, same outfit as the sheet: cream varsity jacket with green trim, blue sailor bow, amber headphones around the neck, blue ribbons with amber alarm-clock ornaments on both hair buns, long pink-to-amber gradient hair. Clean dark-brown line art (#2A1E14), glossy vinyl mini-figure shading, light from the top left. Thick solid white die-cut border around the whole silhouette including props and effect marks. ONE sticker, centred in a 1024×1024 square with 10% margin, flat solid #FF00FF magenta background everywhere outside the white border (also between arms and fingers). No text, no letters, no numbers, no real logos. Do not use magenta or hot pink anywhere inside the sticker. Pose: star upgrade finished. She hugs one big glossy app tile (cream with a simple white bell shape) framed in an ornate gold and pearl frame, five small gold stars in a gentle arc above the tile, below her chin. Eyes closed in a blissful proud smile, cheeks pink, cheek resting on the tile, tiny sparkles. No crown.
```

### q05 · 별 하나만 더

```
Use attachment 1 (character sheet) for the design and attachment 2 (SD style reference) for the chibi proportions, line weight and vinyl-figure rendering. SD chibi Miru, waist-up sticker like the reference, same outfit as the sheet: cream varsity jacket with green trim, blue sailor bow, amber headphones around the neck, blue ribbons with amber alarm-clock ornaments on both hair buns, long pink-to-amber gradient hair. Clean dark-brown line art (#2A1E14), glossy vinyl mini-figure shading, light from the top left. Thick solid white die-cut border around the whole silhouette including props and effect marks. ONE sticker, centred in a 1024×1024 square with 10% margin, flat solid #FF00FF magenta background everywhere outside the white border (also between arms and fingers). No text, no letters, no numbers, no real logos. Do not use magenta or hot pink anywhere inside the sticker. Pose: so close, one more to go. She pinches a tiny gold star between thumb and finger next to her winking eye, and points with her other hand at an empty dashed star-shaped socket floating beside her. Playful encouraging grin, head tilted, one small sparkle on the star. No numbers.
```

## X5 · 세트 완성 장면 1장

2단계 세트를 처음 완성했을 때 팝업 위쪽에 한 번 보여 줄 그림이에요. 가운데 아래는 글자와 버튼이 덮으니 비워 둬요. 첨부는 miru-character-sheet.png 한 장이에요. 장면 그림이라 배경까지 그려요(마젠타 아님).

받으면: `docs/design/ui-assets/_sheets/set-complete-scene.png`

```
Use the attached character sheet for the character design: same face, hair, outfit and colours. Landscape key illustration for a casual mobile game, 1536×1024 px, clean anime cel shading with dark-brown line art, rich but uncluttered. Miru, waist-up, slightly right of centre, throws both arms wide like a conductor at the finale. Around her in a wide arc float four big glossy emblems, each with its own light: a green shield on the far left, a red-orange flame upper left, blue spliced film frames upper right, a triple gold starburst on the far right. Four thin beams, one from each emblem in its colour, meet in a round white light above her open right palm. Background: inside of a giant phone at night, deep navy, soft rows of out-of-focus rounded notification cards, gentle warm bokeh. Expression: exhilarated open smile, eyes sparkling, hair and ribbons lifted by the energy. Keep her face and all four emblems inside the upper 70% of the picture; the lower 30% is calm dark navy with almost no detail. No text, no letters, no numbers, no real logos, no user interface.
```
