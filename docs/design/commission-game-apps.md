# 발주서 · 게임 카테고리 (앱 아이콘 8종 + 시너지 아이콘 1종)

이름은 실존 게임·캐릭터·상표에서 따오지 않은 자체 이름이다. 배경색은 게임이 아이콘 타일에 칠한다(전경만 발주).

| # | id | 이름 | 영어 | 권역 | 티어 | 열림(안) | 배경 |
|---|---|---|---|---|---|---|---|
| 1 | game_match | 팡팡매치 | Pop Match | 아시아권 | 3 | Lv 15 | #FF5FA2 |
| 2 | game_jelly | 젤리블라스트 | Jelly Blast | 서양권 | 5 | Lv 44 · 초기화 1회 | #7B61FF |
| 3 | game_dash | 쿠키대쉬 | Cookie Dash | 아시아권 | 5 | Lv 48 · 초기화 1회 | #FFB020 |
| 4 | game_arena | 레전드 아레나 | Legend Arena | 동남아권 | 6 | Lv 52 · 초기화 2회 | #2A3B8F |
| 5 | game_royale | 라스트 서바이버 | Last Survivor | 동남아권 | 6 | Lv 56 · 초기화 2회 | #FF6A2B |
| 6 | game_kingdom | 킹덤 레이드 | Kingdom Raid | 서양권 | 7 | Lv 62 · 초기화 3회 | #3A9B4A |
| 7 | game_monster | 몬스터 워크 | Monster Walk | 글로벌 | 7 | Lv 66 · 초기화 4회 | #00B5E2 |
| 8 | game_blocks | 블록 월드 | Block World | 글로벌 | 8 | Lv 70 · 초기화 5회 | #E23B3B |

## 1. 앱 아이콘 시트 (→ `docs/design/app-icons/_game-sheet.png`)

```
ONE image only: a sprite sheet. Draw every item in its own grid cell, in the exact order listed (left to right, top to bottom). Each item is centred in its cell with at least 12% empty margin on every side; items never touch, overlap or cross cell borders. Same scale, outline weight and lighting for all items. Transparent background; if transparency is impossible, fill everything outside the items with flat solid #FF00FF magenta. No grid lines, no cell borders, no labels, no numbers, no text anywhere.

Grid: 4 columns × 2 rows, each cell 512×512 px (sheet 2048×1024).

Style: flat vector Android app icon FOREGROUNDS only (no rounded-square tile, no background colour inside the cell). Bold simple shapes, no outlines, no gradients, no shadows, no texture, no text. Each subject fits inside a centred circle of 66% of the cell width. Must read at 48 px. Original designs for made-up games: do not imitate any real game, character, mascot, logo or brand.

Items, left to right, top to bottom:
1. three round candy gems in a row, the middle one bursting with a small star-shaped pop
2. a wobbly translucent jelly cube with a happy face, splitting apart in a little splash
3. a round cookie character with chocolate-chip eyes, running to the right, three speed lines behind
4. two crossed swords over a hexagonal shield, one blue side and one red side (two teams)
5. a small parachute dropping into the middle of a dashed shrinking circle
6. a chunky castle tower with a flag, a round boulder flying at it in an arc
7. a cute round one-eyed monster sitting on top of a map location pin
8. toy building blocks stacked into a tiny smiling square-headed figure waving
```

## 2. 시너지 아이콘 (→ `docs/design/ui-assets/v2-synergy/game.png`)

```
ONE image only, transparent background (if impossible, flat #FF00FF magenta), 512×512, no text.

Style: Sticker-style game icon. Thick dark ink outline #1A0E06 (about 5% of icon width), rounded corners. Hard drop shadow in the same ink colour offset straight down about 4%, no blur. Fill with a vertical two-colour gradient (light top, rich bottom) plus one glossy highlight shape at the top left (white 25-35%). Light from the top left, slightly chubby bevelled volume. No realistic texture, no noise, no glow. No letters, numbers, emoji or logos. Do not imitate real brands (battery makers, carriers, app stores). Must stay recognisable by silhouette at 48 px. Keep size, outline weight and angle consistent within a set. Subject centred inside an 80% safe area.

Match an existing set of round synergy badges (glossy coloured circle with a cream pictogram in the middle, thick dark outline).

Item: a round glossy orange badge #FF8A1F with a cream game controller (d-pad on the left, two round buttons on the right) in the middle.
```
