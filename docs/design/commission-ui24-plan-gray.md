# 발주서 UI 24. 두 수 연결 표식 · 그레이스케일 부품 12종 (12-20)

UI 23(주황 스티커)은 선이 굵고 색이 박혀서 화면 줄 테두리(2px)와 안 맞았어요(사용자 피드백 12-20). 이번엔 무채색·얇은 선으로 받아서 색·두께·빛은 코드에서 맞춰요.

해결할 문제
1. 미래시 칸 표시가 굵음 → 얇은 링(1)·모서리 틱(2)
2. 줄 테두리가 이중선처럼 보임 → 얇은 9-slice 프레임(4) 하나만, 기존 금색 줄 테두리는 두 수 줄에서 끔
3. 사슬이 가운데 줄에 가려짐 → 카드 바깥 왼쪽 여백의 레일(6~8)·가운데 노드(9). 사슬 띠(10)는 대체안
성공 순간: 끊어진 고리 두 조각(11·12)이 따로 날아가고, 빛은 기존 FX 키트.

받으면 `docs/design/ui-assets/_sheets/ui-plan2.png`. 자르기·변환·연결은 화면 세션(`img/ui/plan/`). 동작 줄이기: 맥동·흐름·조각 비행 없이 정지 표시 + 섬광 1회.

| # | 파일 | 쓰는 곳 | 화면 크기 |
|---|---|---|---|
| 1 | slot_ring | 미래시 첫 칸(ready) | 44px |
| 2 | slot_ticks | 미래시 칸(possible) 대체안 | 40px |
| 3 | badge_link | 미래시 칸 배지 | 16px |
| 4 | frame_thin | 두 줄 테두리 9-slice | 362×60, 선 2px |
| 5 | glint | 테두리 모서리 반짝 | 10px |
| 6 | rail_top | 왼쪽 레일 위 끝 | 12×12 |
| 7 | rail_mid | 레일 몸통(늘림) | 3px 폭 |
| 8 | rail_bottom | 레일 아래 끝 | 12×12 |
| 9 | rail_node | 레일 가운데 고리 | 8×14 |
| 10 | chain_tile | 사슬 레일 대체안(반복) | 6px 폭 |
| 11 | snap_a | 성공 순간 조각 | 20px |
| 12 | snap_b | 성공 순간 조각 | 20px |

## 붙여 넣을 프롬프트

```
Flat grayscale UI parts for a phone puzzle game. The game tints every part with colour in code, so draw NO colour at all: pure white main body (#FFFFFF), soft light-grey shading (#D9D9D9) on the lower half, one small thin white-to-light-grey highlight, and a thin dark-grey outline #4A4A4A about 1.5% of the cell width. Clean vector look, crisp edges, perfectly even line thickness. No texture, no noise, no glow, no drop shadow, no 3D bevel, no gradients other than the soft lower shading. No letters, numbers, emoji or logos. Everything must stay crisp when shrunk to 10-48 px, so keep shapes simple and lines THIN and uniform.

Twelve parts for a 'two-move link' marker: two notification rows on a board get linked by a thin rail in the side margin, a slim frame hugs each row, and a thin lock-on ring marks one slot in a preview strip. Elegant and light, like modern mobile game HUD line art, not chunky.

Sprite sheet: 4 columns x 3 rows of equal cells, each cell 384x384 px, whole sheet 1536x1152 px.
Row 1, column 1: a thin circle ring filling 70% of the cell, line thickness 4% of the cell, with four very short tick marks just outside it at top, right, bottom and left.
Row 1, column 2: four thin L-shaped corner ticks marking the corners of an empty square that fills 70% of the cell, line thickness 4% of the cell, each arm 15% of the cell long, rounded line ends.
Row 1, column 3: a small round badge filling 60% of the cell: white face, thin outline, and a simple chain-link symbol (two interlocked rounded links, diagonal) drawn as a mid-grey (#8A8A8A) line inside.
Row 1, column 4: an empty rounded-rectangle frame drawn as a SQUARE filling 80% of the cell, corner radius 18% of the side, line thickness only 3% of the side, perfectly uniform on all four sides, nothing inside.
Row 2, column 1: one tiny thin four-point glint sparkle, long thin rays, filling 40% of the cell.
Row 2, column 2: the TOP cap of a vertical rail: a thin bar (thickness 6% of the cell) that comes in horizontally from the right, turns down with a rounded 90-degree corner and runs straight down to the bottom edge of the drawing; a small round rivet dot at its right end. Like the top of a ┌ bracket.
Row 2, column 3: the MIDDLE of the rail: one straight vertical bar of exactly the same thickness, perfectly uniform from top to bottom, filling 80% of the cell height, so it can be stretched.
Row 2, column 4: the BOTTOM cap of the rail: the mirror of the top cap: a thin vertical bar that runs down, turns right with a rounded 90-degree corner, ends in a small round rivet dot. Like the bottom of a └ bracket.
Row 3, column 1: a small rail node: two thin interlocked rounded links stacked vertically (like two chain links), line thickness 5% of the cell, filling 45% of the cell height.
Row 3, column 2: a thin vertical chain strip of exactly four interlocked links (front link, side link, front link, side link), line thickness 4% of the cell, filling 80% of the cell height, evenly spaced so the strip repeats seamlessly top to bottom.
Row 3, column 3: the upper-left half of a thin ring link snapped in two (a curved C-shaped piece with a small jagged break at each end), line thickness 5% of the cell.
Row 3, column 4: the matching lower-right half of the same snapped link, same thickness.

ONE image only: a sprite sheet. Draw every item in its own grid cell, in the exact order listed (left to right, top to bottom). Each item is centred in its cell with at least 10% empty margin on every side; items never touch, overlap or cross cell borders. Same line weight and lighting for all items. Fill everything outside the items (and the empty insides of rings, frames and links) with flat solid #FF00FF magenta (no transparency, no gradient, no shadow on the background). The items themselves contain only white, greys and dark grey, never any colour. No grid lines, no cell borders, no labels, no numbers, no text anywhere. Grid: 4 columns × 3 rows, each cell 384×384 px (sheet 1536×1152).
```
