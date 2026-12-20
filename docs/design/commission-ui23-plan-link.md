# 발주서 UI 23. 두 수 연결 표식 8종 (12-20)

두 수 설계(forecastPlan)의 표시는 지금 캔버스에 선만 그려요. 판의 두 줄은 주황 점선 테두리, 왼쪽은 세로선과 점 두 개, 미래시 칸은 주황 원 안의 선 아이콘이에요. 게임의 다른 스티커 아이콘·FX 키트와 무게가 안 맞고 디버그 표시처럼 보여요(사용자 피드백 12-20). 리드 세션 lead-queue 「12/20 후속」 §4의 예외 범위(미래시 연결 표식·성공 순간 FX)에 해당해요.

- 기존 그림으로 안 되는 이유: 사슬·고리처럼 "두 줄이 묶였다"는 재질을 가진 그림이 없어요. 줄 테두리 프레임(frames/)은 등급용이라 색과 모양이 겹쳐요.
- 성공 FX의 빛·번개는 이미 받은 fx-electric·fx-energy·fx-light를 써요. 이번 발주는 단단한 조각만 받아요.
- 받으면 `docs/design/ui-assets/_sheets/ui-plan.png`에 시트 그대로 넣어 주세요. 자르기·배경 제거·변환·연결은 화면 세션이 해요(`img/ui/plan/<파일>.webp`).
- 동작 줄이기: 사슬 흐름·고리 흔들림·끊김 조각 비행 없이 frame_on + 정지 사슬 + 섬광 1회만 써요.

| # | 파일 | 쓰는 곳 | 실제 표시 크기 | 받을 크기 |
|---|---|---|---|---|
| 1 | link_front | 두 줄 왼쪽을 잇는 사슬(정면 고리), 반복 배치 | 14×18px | 128 |
| 2 | link_side | 사슬(옆 고리), 1과 번갈아 | 6×18px | 128 |
| 3 | clamp | 사슬 끝이 줄 왼쪽 가장자리를 무는 집게 | 24×24px | 128 |
| 4 | frame_idle | ready 두 줄 테두리 9-slice, 기본 | 358×60px, 테두리 4~5px | 256 |
| 5 | frame_on | 같은 테두리, 맥동 최고점·동작 줄이기 정지 | 358×60px | 256 |
| 6 | badge_link | 미래시 칸 오른쪽 위 고리 배지(possible) | 18×18px | 128 |
| 7 | slot_lock | 미래시 첫 칸을 감싸는 모서리 4개(ready) | 44×44px | 192 |
| 8 | link_snap | 성공 순간 끊어지는 고리 두 조각 | 40×40px | 192 |

## 붙여 넣을 프롬프트

```
Sticker-style game UI pieces. Thick dark ink outline #1A0E06 (about 5% of the piece's short side), rounded corners. Hard drop shadow in the same ink colour offset straight down about 4%, no blur. Fill with a vertical two-colour gradient (light top, rich bottom) plus one glossy highlight shape at the top left (white 25-35%). Light from the top left, slightly chubby bevelled volume. No realistic texture, no noise, no glow. No letters, numbers, emoji or logos. Must stay readable at 14-24 px. Same outline weight, shadow and angle on every piece.

Eight pieces for a 'two-move link' marker in a phone puzzle game about clearing notifications: two matching notification rows on the board get chained together, and the chain snaps when the player lands the combo. Main colour: hot orange #FF7A00 to amber #FFB000, cream #FFF6E0 highlights, a little white. Same family as the game's other sticker icons (chunky, glossy, toy-like).

Sprite sheet: 4 columns x 2 rows of equal cells, each cell 512x512 px, whole sheet 2048x1024 px.
Row 1, column 1: ONE chunky chain link seen from the front, a vertical rounded oval ring (taller than wide, about 3:4) with a clear hole in the middle, orange metal-toy look.
Row 1, column 2: ONE chain link seen from the side, a thin vertical rounded bar of the same height and colour as the front link, so the two can alternate in a straight vertical chain.
Row 1, column 3: a small rounded clamp clip, like a chubby C-shaped clasp opening to the right, orange with a cream highlight, a tiny ring on its left side where a chain attaches.
Row 1, column 4: an empty rounded-rectangle frame drawn as a SQUARE (corner radius about 22% of the side), uniform thick orange border about 9% of the side, perfectly even thickness on all four sides, the inside completely empty showing the background. Calm, slightly darker orange.
Row 2, column 1: the same square frame as row 1 column 4 with exactly the same size, corners and border thickness, but brighter and hotter (amber-yellow top edge highlight), plus one tiny four-point sparkle sitting on the top-left corner and one on the bottom-right corner, overlapping the border only.
Row 2, column 2: a round glossy orange badge coin with a white two-link chain symbol (two interlocked rounded links, diagonal) on its face.
Row 2, column 3: four separate thick L-shaped corner brackets arranged as the corners of an empty square (like a target lock-on frame), orange with cream highlight, the middle completely empty.
Row 2, column 4: one chain link snapped in two: the two curved halves flying apart diagonally (upper-left and lower-right), a small jagged break on each end, three tiny orange chips between them.

ONE image only: a sprite sheet. Draw every item in its own grid cell, in the exact order listed (left to right, top to bottom). Each item is centred in its cell with at least 12% empty margin on every side; items never touch, overlap or cross cell borders. Same scale, outline weight and lighting for all items. Fill everything outside the items (and the empty insides of the frames, rings and brackets) with flat solid #FF00FF magenta (no transparency, no gradient, no shadow on the background). Never use magenta or pink close to #FF00FF inside the items. No grid lines, no cell borders, no labels, no numbers, no text anywhere. Grid: 4 columns × 2 rows, each cell 512×512 px (sheet 2048×1024).
```
