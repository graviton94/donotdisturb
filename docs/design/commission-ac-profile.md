# 발주서 AC · 프로필 테두리 8종 + 미루 프로필 6종 (12-24)

지금은 테두리를 색 고리로, 미루 사진을 기존 SD의 얼굴 부분으로 대신하고 있어요. 데이터로 파는 사진 6장은 게임에 없는 차림이어야 살 이유가 생겨요.

### AC1 · 프로필 테두리 8종 (시트 1장, 2048×1024)

- 첨부 없음. 받으면 칸마다 잘라 `tools/game-page/ui/frame/<이름>.webp` 256px. 순서: lv20, lv40, lv60, lv90, lv120, rank_top100, rank_top10, rank_first
- 화면: `avatar()`의 고리와 숫자표 자리에 겹쳐요. 숫자는 게임이 써요.

```
Sticker-style mobile game icons. Thick dark ink outline #251A45 (about 5% of icon width), rounded corners, chubby toy-like volume with glossy highlights at the top left. Light from the top left. Rich two-tone fills, clean cel shading, no realistic texture, no noise, no outer glow. No letters, no numbers, no emoji, no real logos. No wings, no feathers, no laurel wreaths, no loose stars or sparkles around the item.

Eight round picture frames for player profiles in a cute phone game about clearing notifications. Each frame is a ring around an EMPTY round hole; the game puts a portrait in the hole and shows the frame at 44 to 92 px, so use big simple shapes and few details.
The hole is a perfect circle, exactly centred in the cell, 336 px across, and filled with the same flat #FF00FF as the background. The ring is about 40 px thick. Ornaments sit only on the outer half of the ring and never cover the hole. The bottom centre of every ring carries ONE empty flat pill-shaped plate, 150 px wide and 70 px high: leave it blank, the game writes a number there.

Sprite sheet: 4 columns x 2 rows of equal cells, each cell 512x512 px, whole sheet 2048x1024 px. Frames get richer from left to right.
Row 1, column 1: LEVEL 20. A smooth mint-green ring #A5F0C5 to #1F9A58, plain, dark green plate.
Row 1, column 2: LEVEL 40. A sky-blue ring #A9D8FF to #1F6FE0 with two small round bolts left and right, blue plate.
Row 1, column 3: LEVEL 60. A violet ring #E0B8FF to #7B3FE0 with a small notification bell on top, violet plate.
Row 1, column 4: LEVEL 90. A coral-red ring #FFB4A0 to #E23B3B with a bell on top and a folded ribbon behind the plate, red plate.
Row 2, column 1: LEVEL 120. A double ring, dark navy outside and holographic mint-to-violet inside, a faceted gem on top, navy plate.
Row 2, column 2: TOP 100. A polished copper ring #FFD9B0 to #A85528 with a raised check mark badge on top, copper plate.
Row 2, column 3: TOP 10. A polished gold ring #FFF0A0 to #E08A00 with a small medal on top and short royal-blue ribbon tails beside the plate, dark gold plate.
Row 2, column 4: FIRST PLACE. The richest: a thick gold ring with a red enamel inlay and a chunky three-point gold crown standing on top, deep red plate.

ONE image only: a sprite sheet. Draw every item in its own grid cell, in the exact order listed (left to right, top to bottom). All holes have the same size and the same position in their cells. Keep at least 6% empty margin on every side; items never touch or cross cell borders. Same line weight and lighting for all items. Fill everything outside the items and inside the holes with flat solid #FF00FF magenta (no transparency, no gradient, no shadow on the background). Never use magenta or hot pink inside the items. No grid lines, no cell borders, no labels, no text anywhere.
```

### AC2 · 파는 프로필 6종 (시트 1장, 1536×1024)

- 첨부 두 장: `miru-character-sheet.png` + `miru-sd-ref-v2.png`
- 받으면 `tools/game-page/ui/mascot/pf1..pf6.webp`. 순서: night, sleepy, headphones, cards, glasses, star. `PIC_ART`와 `MiruPicture.art`를 새 이름으로 바꿔요.

```
Use attachment 1 (character sheet) for who she is: face, hair, outfit and colours. Use attachment 2 (four finished SD stickers) for the drawing style, and match it exactly: chibi proportions, big glossy amber eyes, thick clean dark-brown line art (#2A1E14), glossy vinyl mini-figure shading with crisp white hair highlights, saturated royal-blue ribbons.

Six profile portraits of the same girl, SD chibi Miru, for a round picture 44 to 92 px wide. Each is a close-up: her whole head with both hair buns and ribbons fills the cell, shoulders cut off by the bottom edge of the cell. The face is centred. Props stay close to the face, big and simple. Each portrait wears something she does not wear in the rest of the game, because players buy these.

Sprite sheet: 3 columns x 2 rows of equal cells, each cell 512x512 px, whole sheet 1536x1024 px.
Row 1, column 1: NIGHT. Navy pyjama hood with a small moon pin, one finger on her lips, a sly wink.
Row 1, column 2: SLEEPY. A sleep mask pushed up on her forehead, hugging a round pillow under her chin, half-closed eyes, happy drowsy smile.
Row 1, column 3: MUSIC. Big glossy cream over-ear headphones worn on her head, eyes closed, singing.
Row 2, column 1: CARDS. A dealer's green visor, holding a fan of three blank cards next to her cheek, confident grin.
Row 2, column 2: GOGGLES. Round pilot goggles over her eyes with mint lenses, big open-mouth laugh.
Row 2, column 3: PARTY. A small striped party hat between her buns, cheeks puffed, blowing a party horn.

ONE image only: a sprite sheet, in the exact order listed. Each portrait stays inside its own cell and never crosses a cell border at the left, right or top. No white sticker border here. Fill the background of every cell with flat solid #FF00FF magenta (no transparency, no gradient, no shadow). Never use magenta or hot pink inside the drawings. No grid lines, no labels, no text or numbers anywhere.
```
