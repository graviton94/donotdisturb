# 미르 스티커 · SD 피규어 스프라이트 발주서

정본: `model-sheet-v2.png` (12/3 교체: 머리띠 없음, 양쪽 번에 파란 리본 + 앰버 알람시계 장식). **모든 발주에 이 시트를 참조 이미지로 첨부**하고, `character-sheet.md`의 CHARACTER CANON 블록과 아래 STYLE 블록을 프롬프트 앞에 붙인다.

## 쓰는 곳

| 시트 | 쓰는 곳 |
|---|---|
| A. 안내·온보딩 | 첫 실행 안내, 메뉴 첫 설명, 처음 하는 행동 손가락 안내 옆, 빈 화면 |
| B. 콤보·흥분 | 연쇄 단계 달성(4·6·9연쇄), 피버 시작, 최고 기록, 레벨업 |
| C. 상태·감정 | 에너지 부족, 오프라인 복귀, 스팸·전화 돌발, 실패 |
| D. 보상·상점 | 보상 카드, 상점 구매, 교환소, 패스 |
| G. 화면 상황 소품 (12/4 발주) | 빈 화면(덱·받기함), 대기, 강화, 초기화, 동기화, 이벤트 카드, 광고 보상, 도감, 버튼 안내, 도크 위 쉬는 자리 |
| E. 얼굴 스티커 | 말풍선·토스트·버튼 옆 작은 얼굴 (48~64px) |

## STYLE 블록 (CANON 블록 다음에 붙인다)

```
STYLE — sticker + SD figure. Use the attached model sheet as the exact character reference (face, hair, ribbons and clock charms on both buns, outfit, colours, emblem; NO headband).
- SD proportions: 2.5 heads tall, big head, small body, short limbs, same outfit details as the reference.
- Rendering: like a glossy vinyl mini-figure: soft rounded volumes, smooth gradient shading, one bright specular highlight on the hair and eyes, gentle rim light, no texture.
- Sticker finish: clean dark-brown line art (#2A1E14), then a thick solid WHITE die-cut border (about 4% of the sticker width) around the whole silhouette including props and effect marks, plus a very soft drop shadow under the sticker.
- Small cartoon effect marks (sparkles, sweat drops, motion lines, hearts, "!" bursts) are allowed and sit inside the white border; no letters, no words, no numbers except the red badge "1" on the bell emblem.
- Never draw real company logos. Keep every colour inside the canon palette.
```

## 공통 시트 규칙 (STYLE 다음에 붙인다)

```
ONE image only: a sprite sheet, 4 columns × 3 rows, each cell 512×512 px (sheet 2048×1536). Each sticker is centred in its cell with at least 8% empty margin; stickers never touch or cross cell borders. Transparent background; if transparency is impossible, fill everything outside the stickers with flat solid #FF00FF magenta. No grid lines, no labels, no text. Same scale for the character in every cell (head about 45% of the cell height), same lighting from the top-left.
```

## A. 안내·온보딩 (4×3)

```
Poses, left to right, top to bottom:
1. waving hello with a big smile
2. pointing up-right with the index finger, explaining (eyes on the viewer)
3. pointing down-left, explaining
4. holding up the phone screen toward the viewer, cheerful
5. swiping a finger sideways across the phone screen (teaching the swipe), motion lines
6. holding a small blank white sign board with both hands (sign is empty)
7. thumbs up with a wink
8. hand on chin, thinking, small "?" puff
9. pointing at a floating amber notification bell
10. clapping, sparkles
11. peeking in from the left edge of the cell, only head, hands and shoulders visible
12. bowing politely, "thank you" pose
```

## B. 콤보·흥분 (4×3)

```
Poses, left to right, top to bottom:
1. small cheer, one fist up ("nice")
2. both fists up, jumping, sparkles
3. shocked wide eyes, hair standing up, "!" burst
4. riding a lightning bolt, fever mode, electric sparks in amber and blue
5. headphones on, dancing, music notes
6. victory V-sign, starry eyes
7. hands on cheeks, screaming with excitement, hearts
8. flying through the air in a superhero pose
9. holding a gold trophy above her head
10. sweating and grinning, phone buzzing like crazy in her hand (combo frenzy)
11. fire-hot pose: both arms out, little amber flames around her (not burning)
12. collapsed happily on the floor, swirl eyes, after a huge combo
```

## C. 상태·감정 (4×3)

```
Poses, left to right, top to bottom:
1. sleepy, yawning, holding the alarm clock (offline / away)
2. waking up and stretching, sun sparkles (welcome back)
3. holding an empty battery (no green cells), sad tears (out of energy)
4. plugging a cable into a power bank, relieved smile (recharging)
5. buried under a pile of notification cards, only head and one hand out, panic
6. angry pout, swatting away a red spam card
7. on the phone, bored face, a long sales-pitch speech bubble with only dots (spam call)
8. holding a cracked phone, teary (crash / error)
9. hiding behind her backpack, scared, sweat drops
10. dizzy, swirl eyes, little stars circling
11. "do not disturb": eyes closed, finger on lips, crescent moon
12. determined face, rolling up her sleeves, ready to try again
```

## D. 보상·상점 (4×3)

```
Poses, left to right, top to bottom:
1. opening a red gift box, golden light coming out
2. hugging a pile of gold coins
3. holding a big purple gem with both hands, sparkly eyes
4. shopping: carrying a little shopping bag with the bell emblem
5. tapping "buy" on the phone, excited
6. receiving a sealed envelope ticket, happy
7. wearing a tiny crown, smug (premium)
8. holding a calendar page with a check mark (daily check-in)
9. catching falling confetti with open arms
10. counting coins on her fingers, thinking
11. presenting with both open palms toward the bottom of the cell (to introduce an item)
12. bowing with a small gift held out (thank you for buying)
```

## E. 얼굴 스티커 (4×4, 칸 256×256, 시트 1024×1024)

규칙 블록의 격자만 `4 columns × 4 rows, each cell 256×256 px (sheet 1024×1024)`로 바꾸고, 머리와 어깨까지만 그린다.

```
Head-and-shoulders face stickers, left to right, top to bottom:
1 happy, 2 big laugh, 3 wink, 4 smug,
5 surprised, 6 shocked, 7 thinking, 8 confused,
9 sleepy, 10 crying, 11 angry pout, 12 panic sweat,
13 starry eyes, 14 love hearts, 15 determined, 16 bowing/apologetic
```

## G. 화면 상황 소품 (4×3, 12/4 발주 · 프롬프트 원문은 `docs/design/commissions.json` pending `mascot-g`)

D 시트와 같은 상반신 규격. 감정보다 **그 화면을 말해 주는 소품**을 들고 있는 그림이 모자라서 추가했다.

| 칸 | 그림 | 쓰는 곳 |
|---|---|---|
| g01 | 빈 카드 들고 갸웃 | 덱 빈칸 |
| g02 | 빈 상자 들고 으쓱 | 받기함이 빌 때 |
| g03 | 시계 보며 기다림 | 내일 다시, 대기 시간 |
| g04 | 장난감 망치 | 강화 |
| g05 | 큰 빨간 버튼 누르기 | 초기화 |
| g06 | 구름 안기 | 동기화 |
| g07 | 카드 부채 | 이벤트 카드 |
| g08 | 폰으로 영상 보기 | 광고 보상 |
| g09 | 앱 타일 상자 | 도감, 앱 상점 다 모음 |
| g10 | 아래 가리키기 | 버튼·손가락 안내 옆 |
| g11 | 턱 괴고 쉬기 | 도크 위 쉬는 자리 (58px 동그라미) |
| g12 | 꾸벅 졸기 | 도크 자리, 오래 안 놀 때 |

빈 화면은 g02(받기함) · g09(앱 상점 다 모음) · g01(덱 빈칸)을 사용한다. 도크에서는 g11로 쉬다가 조작이 오래 없으면 g12로 바꾼다.

## 반입 규칙

- 받은 시트는 `docs/design/mascot/sheets/<A|B|C|D|E>.png`로 넣는다. 화면 세션이 잘라서 `tools/game-page/ui/mascot/<시트>-<번호>.webp`로 반입한다.
- 정본과 다른 점(머리띠가 그려짐, 리본·시계 장식 위치, 종 문양 배지, 색)이 보이면 그 칸만 다시 뽑는다.
