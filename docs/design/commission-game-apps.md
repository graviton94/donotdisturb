# 발주서 · 게임 카테고리 앱 아이콘 8종 v2 (원작 패러디)

1차 납품(`app-icons/_rejected/game-sheet-v1-generic.png`)은 원작이 떠오르지 않는 일반 그림이라 다시 발주한다. 기존 패러디 아이콘(듀오링구·래딧·로빈훗훗·마마고)처럼 원작 아이콘의 실루엣·마스코트·색을 따르고 말장난 비틀기 하나를 넣는다. 이름은 기존 규칙(말장난·끝 글자 반복)을 따르고 캐릭터 고유명은 쓰지 않는다. 배경색은 게임이 칠한다.

| # | id | 이름 | 패러디 대상(장르) | 권역 | 티어 | 열림(안) | 배경 |
|---|---|---|---|---|---|---|---|
| 1 | game_match | 애니빵 | match-3 puzzle app (Korean animal-matching style) | 아시아권 | 3 | Lv 15 | #FFE24A |
| 2 | game_jelly | 캔디크러쉬쉬 | famous candy match-3 app | 서양권 | 5 | Lv 44 · 초기화 1회 | #8FD3FF |
| 3 | game_dash | 쿠키런런 | gingerbread-cookie runner app | 아시아권 | 5 | Lv 48 · 초기화 1회 | #FF9A2E |
| 4 | game_arena | 모바일 레전드드 | 5v5 mobile MOBA app | 동남아권 | 6 | Lv 52 · 초기화 2회 | #2B2F7A |
| 5 | game_royale | 프리 파이어어 | battle-royale shooter app | 동남아권 | 6 | Lv 56 · 초기화 2회 | #1C1C1C |
| 6 | game_kingdom | 클래시 오브 클랜랜 | village-raid strategy app | 서양권 | 7 | Lv 62 · 초기화 3회 | #E84A3A |
| 7 | game_monster | 몬스터 고고 | location-based monster-catching app | 글로벌 | 7 | Lv 66 · 초기화 4회 | #FFFFFF |
| 8 | game_blocks | 로블롹스 | block-world sandbox app | 글로벌 | 8 | Lv 70 · 초기화 5회 | #FFFFFF |

## 앱 아이콘 시트 (→ `docs/design/app-icons/_game-sheet.png`)

```
ONE image only: a sprite sheet. Draw every item in its own grid cell, in the exact order listed (left to right, top to bottom). Each item is centred in its cell with at least 12% empty margin on every side; items never touch, overlap or cross cell borders. Same scale, outline weight and lighting for all items. Transparent background; if transparency is impossible, fill everything outside the items with flat solid #FF00FF magenta. No grid lines, no cell borders, no labels, no numbers, no text anywhere.

Grid: 4 columns × 2 rows, each cell 512×512 px (sheet 2048×1024).

These are PARODY app icons for a comedy phone game: each one must make players instantly think of a famous mobile game's real launcher icon (same silhouette, mascot type and colours), plus exactly one visible joke twist described below. Do not copy any logo exactly, no letters or text.

Style (match an existing set): flat vector Android app icon FOREGROUNDS only, transparent background, no rounded-square tile. Bold clean shapes, flat colours with at most one subtle shading tone, no outlines, no texture, no drop shadow. Each subject fits inside a centred circle of 66% of the cell width and reads at 48 px.

Items, left to right, top to bottom:
1. (match-3 puzzle app (Korean animal-matching style)) a cute round white rabbit face with pink cheeks and big shiny eyes, like a classic casual animal-matching game mascot. TWIST: the rabbit's head is a fluffy bread bun with a toasted brown top and a little steam curl. Palette #FFFFFF, #FF9EC4 cheeks, #C98A4B toasted top.
2. (famous candy match-3 app) a big glossy orange wrapped candy with twisted wrapper ends and white candy stripes, in the bright candy-shop look of the famous candy match-3 game. TWIST: the candy is cracked in half with little sugar shards flying out (the 'crush'). Palette #FF8A1F, #FFC53D, #FFFFFF stripes, #FF4F7B wrapper.
3. (gingerbread-cookie runner app) the face of a cheerful gingerbread-man cookie with white icing eyebrows, a wide grin and a red gumdrop button, like the hero of the famous cookie runner game. TWIST: he is drenched in sweat and wearing a tiny sweatband, out of breath from running twice ('런런'). Palette #C8733A cookie, #FFFFFF icing, #E83A3A gumdrop, #4FC3F7 sweat.
4. (5v5 mobile MOBA app) a golden heraldic shield emblem with a sharp sword behind it and wing shapes on both sides, in the epic gold-and-indigo style of a famous Southeast-Asian mobile MOBA logo. TWIST: the sword blade is a smartphone stylus and the shield has a tiny battery-low icon. Palette #F5C542 gold, #FFE58A highlight, #2B2F7A indigo.
5. (battle-royale shooter app) a bold stylised orange-yellow flame emblem with sharp angular tongues, in the style of a famous Southeast-Asian battle-royale game logo. TWIST: the flame burns on the head of a giant match stick that is hanging from a small parachute. Palette #FF6A00, #FFC400, #FFFFFF parachute, #8B5A2B match stick.
6. (village-raid strategy app) the angry face of a blond barbarian with a huge bushy yellow moustache, thick eyebrows and gritted teeth, in the style of the famous village-raid strategy game. TWIST: his huge moustache is braided and curled into the shape of a sword. Palette #FFC83D hair, #F2B48A skin, #FFFFFF teeth, #6B3A1E brows.
7. (location-based monster-catching app) a round red-over-white capture ball with a thick black band and a white centre button, in the style of the famous location-based monster-catching game. TWIST: the ball is stretched into the shape of a map location pin, with the pointed tip at the bottom. Palette #E3350D, #FFFFFF, #222222 band.
8. (block-world sandbox app) a single dark charcoal square tilted about 15 degrees with a small square hole cut in its centre, in the minimal style of a famous block-world sandbox platform logo. TWIST: the square hole is a tiny smiling blocky face (two square eyes and a square mouth). Palette #393B3D, #FFFFFF.
```

## 시너지 아이콘 (→ `docs/design/ui-assets/v2-synergy/game.png`)

이전 발주서 그대로(주황 광택 배지 + 크림색 게임패드).

```
ONE image only, transparent background (if impossible, flat #FF00FF magenta), 512×512, no text.

Style: Sticker-style game icon. Thick dark ink outline #1A0E06 (about 5% of icon width), rounded corners. Hard drop shadow in the same ink colour offset straight down about 4%, no blur. Fill with a vertical two-colour gradient (light top, rich bottom) plus one glossy highlight shape at the top left (white 25-35%). Light from the top left, slightly chubby bevelled volume. No realistic texture, no noise, no glow. No letters, numbers, emoji or logos. Do not imitate real brands (battery makers, carriers, app stores). Must stay recognisable by silhouette at 48 px. Keep size, outline weight and angle consistent within a set. Subject centred inside an 80% safe area.

Match an existing set of round synergy badges (glossy coloured circle with a cream pictogram in the middle, thick dark outline).

Item: a round glossy orange badge #FF8A1F with a cream game controller (d-pad on the left, two round buttons on the right) in the middle.
```
