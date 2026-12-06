# 마스코트 정본 설정 · 미루

원본 컨셉: `concept-v0.png` (사용자 제공 12/3). **현재 정본 시트: `model-sheet-v2.png`** (머리띠 없음, 양쪽 파란 리본 + 알람시계 장식). 아래 정본은 그 인상(긴 웨이브 머리, 양쪽 번의 리본 + 알람시계 장식, 후드 재킷 + 세일러 리본, 플리츠 스커트, 알람시계 머리핀·가방 장식, 폰을 든 포즈)을 따르고, 색을 게임 팔레트(앰버 + 파랑 + 초록)로 바꾼다.


시즌 발주에서는 이 시트의 인물 속성을 고정하고, 승인 시즌 시트에서 복장과 소품을 가져온다. 새 자세와 상황 컷의 공통 양식은 [미루 시즌 일러스트 발주 규칙 §1–4](season-art-commission.md)에 있다.

## 바꾼 점 (컨셉 v0 → 정본)

| 항목 | v0 | 정본 | 이유 |
|---|---|---|---|
| 상징 문양 | 안드로이드 로봇 로고 | 빨간 숫자 배지가 붙은 **알림 종** 문양 | 실존 상표 회피, 게임 주제(알림) |
| 머리 장식 | 로봇 더듬이 | **머리띠 없음**, 양쪽 번에 파란 리본 + 앰버 알람시계 (v2) | 상표 회피, 알림 모티프 |
| 머리 | 라벤더 실버 | **은백색, 끝으로 갈수록 꿀색 앰버** 그라데이션 | 앰버 주색 |
| 눈 | 분홍 | **앰버 금색**, 동공에 작은 별 반짝임 | 앰버 주색 |
| 리본·머리핀 리본 | 분홍 | **파랑** (#3A7BFF) | 파랑 포인트 |
| 재킷 포인트 | 연두 | 소매 끝·지퍼 줄 **초록 배터리 칸 무늬** (#34C759) | 초록 포인트, 배터리 |
| 알람시계 소품 | 분홍 | **앰버** 몸통 + 흰 시계판 | 앰버 |
| 스커트 | 회보라 체크 | **남색 체크** (#22306B 바탕, 파랑 선) | 파랑 |
| 폰 | 연보라 | 흰 케이스에 **알림 종 스티커** | 상징 통일 |

## 정본 설정 블록 (다른 프롬프트 앞에 그대로 붙인다)

```
CHARACTER CANON — "Miru", the notification-helper mascot of a comedy phone game. Always follow this exactly.
- Age look: cheerful teen girl, slim, normal anime proportions (about 6 heads tall). (For SD sticker orders add the SD line from sticker-sprites.md; for standing art keep 6 heads.)
- Hair: very long, soft wavy, silver-white at the roots fading to warm honey-amber (#F5B544) at the tips; two small buns high on both sides of the head; long side locks.
- Head ornaments (both sides, symmetric): on EACH bun a big blue ribbon bow (#3A7BFF) with an amber alarm-clock charm (#FFB000 body, white face, two little bells on top) pinned at its centre. NO headband, no antennae.
- Eyes: large, warm amber-gold (#E8A400) with a small star-shaped highlight; light blush.
- Outfit: oversized white hooded zip jacket, cuffs and zipper tape printed with a green battery-cell pattern (#34C759 cells on white); white sailor collar with a blue (#3A7BFF) bow; navy plaid pleated skirt (#22306B with #3A7BFF lines); white thigh-high socks; chunky white sneakers with amber laces and a green sole stripe.
- Accessories: white over-ear headphones around the neck with amber ear cups; small black backpack with an amber alarm-clock keychain.
- Emblem: a round amber notification BELL with a small red number badge (#FF3B30) — appears on the jacket sleeve, the backpack and the phone case. Never draw any real company logo (no Android robot, no app-store logos).
- Phone: white smartphone with the bell emblem sticker.
- Palette (only these): amber #FFB000 / honey #F5B544 / gold eye #E8A400, blue #3A7BFF, navy #22306B, green #34C759, red badge #FF3B30, white #FFFFFF, ink line #2A1E14, skin #FFE6D6.
- Style: clean anime cel shading, crisp dark-brown line art (#2A1E14), soft single-tone shadows, no painterly texture.
```

## 1. 정본 설정화(모델 시트) 프롬프트

```
[paste the CHARACTER CANON block above]

ONE image, landscape 3:2, character MODEL SHEET on a plain light warm-grey background (#F3F0EA), evenly lit, everything fully visible, nothing cropped. No text, no labels, no numbers, no watermark.

Layout:
- Left third: one large key pose, waist-up, leaning toward the viewer, one hand reaching out, the other holding the phone, open happy smile.
- Middle: full-body TURNAROUND at normal proportions, same height and scale, feet on one baseline: front view, 3/4 view, side view, back view (backpack and hair fully readable from behind).
- Right column top: the same character as a CHIBI (2.5 heads), front view and 3/4 view, same outfit and colours.
- Bottom strip: 8 head-and-shoulders EXPRESSIONS in equal boxes: big happy smile, surprised (mouth open, startled by a phone buzz), sleepy yawning, pouting angry, teary crying, smug wink, panicking (sweat drops, phone flooded with notifications), sparkling excited (stars in eyes).
- Right column bottom: PROPS drawn separately at large size: the phone (front and back), the amber alarm-clock hairpin, the bell emblem, the headphones, one ribbon-and-clock ornament, one sneaker.
- A row of flat COLOUR SWATCH circles under the props using exactly the canon palette.

Consistency rules: identical face, hair length and parting, outfit details and colours in every view; same line weight everywhere.
```

## 2. 게임 안 스프라이트 시트 프롬프트 (정본 시트를 받은 뒤)

```
[paste the CHARACTER CANON block above]

ONE image: a sprite sheet of the CHIBI version (2.5 heads), 4 columns × 3 rows, each cell 512×512, character centred with 10% margin, transparent background (or flat #FF00FF if transparency is impossible). No text.
Poses, left to right, top to bottom:
1 idle smile, 2 waving hello, 3 pointing up-right (tutorial), 4 thumbs up,
5 cheering with both arms up (reward), 6 surprised jump (new app), 7 holding a gift box, 8 sleepy (away/offline),
9 panicking under falling notification cards, 10 crying (fail / out of energy), 11 smug with phone (shop), 12 bowing thank-you.
Same outfit, colours and proportions in every cell; consistent lighting from top-left.
```

## 쓰는 곳 (예정)

로딩 화면, 첫 실행 안내, 메뉴 첫 설명, 보상 카드 옆, 빈 화면(보유 앱 없음 등), 에너지 부족, 오프라인 복귀, 교환소.
