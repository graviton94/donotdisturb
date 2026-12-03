# 발주서 · 게임 카테고리 앱 아이콘 8종 v3 (원작 패러디)

원작 아이콘의 실루엣·마스코트·색을 따르고, 이름 말장난과 맞는 비틀기 하나를 넣는다. 배경색은 게임이 칠한다. 1차 납품(일반 그림)은 `app-icons/_rejected/`.

| # | id | 이름 | 패러디 대상(장르) | 비틀기 | 권역 | 티어 | 열림(안) | 배경 |
|---|---|---|---|---|---|---|---|---|
| 1 | game_match | 애니빵 | match-3 puzzle app (Korean animal-matching style) | 토끼 머리가 빵 | 아시아권 | 3 | Lv 15 | #FFE24A |
| 2 | game_jelly | 쿠키크러쉬 | famous candy match-3 app | 사탕 포장지 안에 쿠키 | 서양권 | 5 | Lv 44 · 초기화 1회 | #8FD3FF |
| 3 | game_dash | 캔디런 | gingerbread-cookie runner app | 쿠키 러너가 사탕(캔디케인)으로 | 아시아권 | 5 | Lv 48 · 초기화 1회 | #FF9A2E |
| 4 | game_arena | 모바일 레전더리 | 5v5 mobile MOBA app | 전설 등급 아이템처럼 주황 빛·별 3개 | 동남아권 | 6 | Lv 52 · 초기화 2회 | #2B2F7A |
| 5 | game_royale | 프리즈 파이어 | battle-royale shooter app | 불꽃이 얼음으로 얼어붙음 | 동남아권 | 6 | Lv 56 · 초기화 2회 | #1C2A44 |
| 6 | game_kingdom | 클래시 오브 크루 | village-raid strategy app | 장발 대신 크루컷 | 서양권 | 7 | Lv 62 · 초기화 3회 | #E84A3A |
| 7 | game_monster | 포크몬 고 | location-based monster-catching app | 포획 볼이 포크에 꽂힘 | 글로벌 | 7 | Lv 66 · 초기화 4회 | #FFFFFF |
| 8 | game_blocks | 노블록스 | block-world sandbox app | 네모 블록이 동그라미로 | 글로벌 | 8 | Lv 70 · 초기화 5회 | #FFFFFF |

## 앱 아이콘 시트 (→ `docs/design/app-icons/_game-sheet.png`)

```
ONE image only: a sprite sheet. Draw every item in its own grid cell, in the exact order listed (left to right, top to bottom). Each item is centred in its cell with at least 12% empty margin on every side; items never touch, overlap or cross cell borders. Same scale, outline weight and lighting for all items. Transparent background; if transparency is impossible, fill everything outside the items with flat solid #FF00FF magenta. No grid lines, no cell borders, no labels, no numbers, no text anywhere.

Grid: 4 columns × 2 rows, each cell 512×512 px (sheet 2048×1024).

These are PARODY app icons for a comedy phone game: each one must make players instantly think of a famous mobile game's real launcher icon (same silhouette, mascot type and colours), plus exactly one visible joke twist that matches the parody name. Do not copy any logo exactly, no letters or text.

Style (match an existing set): flat vector Android app icon FOREGROUNDS only, transparent background, no rounded-square tile. Bold clean shapes, flat colours with at most one subtle shading tone, no outlines, no texture, no drop shadow. Each subject fits inside a centred circle of 66% of the cell width and reads at 48 px.

Items, left to right, top to bottom:
1. (match-3 puzzle app (Korean animal-matching style)) a cute round white rabbit face with pink cheeks and big shiny eyes, like a classic casual animal-matching game mascot. TWIST: the rabbit's head is a fluffy bread bun with a toasted brown top and a little steam curl. Palette #FFFFFF, #FF9EC4 cheeks, #C98A4B toasted top.
2. (famous candy match-3 app) a big glossy sweet wrapped in a bright orange candy wrapper with twisted ends, in the bright candy-shop look of the famous candy match-3 game. TWIST: inside the wrapper is a chocolate-chip cookie instead of a candy, cracked in half with crumbs flying out. Palette #FF8A1F, #FFC53D wrapper, #D9A066 cookie, #5A3A22 chips.
3. (gingerbread-cookie runner app) a cheerful gingerbread-man-shaped hero running to the right with white icing eyebrows and a wide grin, in the pose and look of the hero of the famous cookie runner game. TWIST: his whole body is made of glossy red-and-white striped hard candy like a candy cane, not cookie. Palette #E83A3A, #FFFFFF stripes, #FFFFFF icing.
4. (5v5 mobile MOBA app) a golden heraldic shield emblem with a sharp sword behind it and wing shapes on both sides, in the epic gold-and-indigo style of a famous Southeast-Asian mobile MOBA logo. TWIST: it is shown as a LEGENDARY loot drop: a bright orange rarity glow ring behind it and three small gold stars underneath. Palette #F5C542 gold, #FFE58A highlight, #FF8A00 legendary glow.
5. (battle-royale shooter app) a bold stylised flame emblem with sharp angular tongues, in the shape of a famous Southeast-Asian battle-royale game's fire logo. TWIST: the flame is frozen solid: icy pale-blue colours, a few icicles hanging from the bottom and a little frost sparkle (fire → freeze). Palette #BFEFFF, #6CCBFF, #FFFFFF highlights.
6. (village-raid strategy app) the angry face of a barbarian with a huge bushy yellow moustache, thick eyebrows and gritted teeth, in the style of the famous village-raid strategy game. TWIST: instead of wild long hair he has a neat flat crew-cut buzz haircut (crew). Palette #FFC83D moustache and hair, #F2B48A skin, #FFFFFF teeth, #6B3A1E brows.
7. (location-based monster-catching app) a round red-over-white capture ball with a thick black band and a white centre button, in the style of the famous location-based monster-catching game. TWIST: the ball is speared on a big silver dinner fork like a meatball (fork). Palette #E3350D, #FFFFFF, #222222 band, #C9D1D9 fork.
8. (block-world sandbox app) the dark charcoal mark of a famous block-world sandbox platform: a shape tilted about 15 degrees with a small square hole cut in its centre. TWIST: there are NO blocks: the famous square has become a perfectly round soft circle, keeping the tilted square hole in the middle. Palette #393B3D, #FFFFFF.
```

## 시너지 아이콘 (→ `docs/design/ui-assets/v2-synergy/game.png`)

이전 발주서 그대로(주황 광택 배지 + 크림색 게임패드).

```
ONE image only, transparent background (if impossible, flat #FF00FF magenta), 512×512, no text.

Style: Sticker-style game icon. Thick dark ink outline #1A0E06 (about 5% of icon width), rounded corners. Hard drop shadow in the same ink colour offset straight down about 4%, no blur. Fill with a vertical two-colour gradient (light top, rich bottom) plus one glossy highlight shape at the top left (white 25-35%). Light from the top left, slightly chubby bevelled volume. No realistic texture, no noise, no glow. No letters, numbers, emoji or logos. Do not imitate real brands (battery makers, carriers, app stores). Must stay recognisable by silhouette at 48 px. Keep size, outline weight and angle consistent within a set. Subject centred inside an 80% safe area.

Match an existing set of round synergy badges (glossy coloured circle with a cream pictogram in the middle, thick dark outline).

Item: a round glossy orange badge #FF8A1F with a cream game controller (d-pad on the left, two round buttons on the right) in the middle.
```
