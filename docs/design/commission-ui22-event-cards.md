# 발주서 UI 22. 이벤트 카드 아이콘 10종

레벨 길·덱·카드 획득 팝업에 지금은 선 아이콘이 들어가 있어요. 옆 줄의 앱 아이콘·도우미 스티커와 무게가 안 맞아서 스티커 아이콘으로 바꿉니다.
ChatGPT에 아래 프롬프트를 붙이고, 같은 계열로 맞추도록 강화 아이콘 시트(`docs/design/ui-assets/_sheets/ui-boost.png`)를 함께 첨부해 주세요(캐릭터가 안 나오는 아이콘이라 캐릭터 시트 대신 이 시트를 씁니다).
받으면 `docs/design/ui-assets/_sheets/ui-cards.png`에 시트 그대로 넣어 주세요. 자르기·배경 제거·256px 변환·게임 연결은 화면 세션이 합니다(`img/ui/card/<파일>.webp`).

| # | 파일 | 카드 |
|---|---|---|
| 1 | card_update | 업데이트 · 덱 앱 하나 무료 +1레벨 |
| 2 | card_allhands | @모두 공지 · 다음 알림 5개가 A·B·A·B·A |
| 3 | card_otp | 인증번호 · 제때 밀면 직전 스와이프 10배 |
| 4 | card_sale | 앱스토어 세일 · 다음 앱 구매 반값 |
| 5 | card_grouptext | 단체 문자 · 모든 앱 줄에 알림 하나씩 더 |
| 6 | card_firmware | 펌웨어 업데이트 · 덱의 모든 앱 +1레벨 |
| 7 | card_lotto | 행운 알림 · 직전 스와이프 × 0~60, 절반은 꽝 |
| 8 | card_birthday | 생일 축하 · 하루 1회 최근 10분 수입 |
| 9 | card_drill | 알림훈련 · 30초 동안 두드릴수록 수입 상승 |
| 10 | card_dnd | 방해 금지 · 20초간 방해 없이 자동 2배속 |

## 붙여 넣을 프롬프트

```
Sticker-style game icon. Thick dark ink outline #1A0E06 (about 5% of icon width), rounded corners. Hard drop shadow in the same ink colour offset straight down about 4%, no blur. Fill with a vertical two-colour gradient (light top, rich bottom) plus one glossy highlight shape at the top left (white 25-35%). Light from the top left, slightly chubby bevelled volume. No realistic texture, no noise, no glow. No letters, numbers, emoji or logos. Do not imitate real brands (battery makers, carriers, app stores). Must stay recognisable by silhouette at 48 px. Keep size, outline weight and angle consistent within a set. Subject centred inside an 80% safe area.

Ten event-card icons for a phone game about clearing notifications. They sit in the level road list and deck rows (26-48 px) and big in the 'card unlocked' popup (120 px). Same family as the game's other sticker icons (the upgrade set: overload battery, sandwich, wide panel, joker card): same outline, shadow, angle and volume. Palette: amber #FFB000, blue #3A7BFF, green #34C759, red #FF3B30, purple #8B5CF6, teal #14B8A6, cream #FFF6E0.

Sprite sheet: 5 columns x 2 rows of equal cells, each cell 256x256 px, whole sheet 1280x512 px.
Row 1, column 1: a rounded app tile in blue with a chunky green upward arrow bursting out of its top, one small sparkle.
Row 1, column 2: a chubby amber megaphone with three small round blue head-and-shoulder silhouettes lined up in front of its mouth.
Row 1, column 3: a small blue padlock with a round green stopwatch badge overlapping its lower right corner.
Row 1, column 4: a red price tag with a punched hole and string, cut cleanly in half by a diagonal line with the two halves slightly apart.
Row 1, column 5: three rounded speech bubbles fanned out like cards, blue, green and amber, each with three small dots.
Row 2, column 1: a square computer chip with short legs on all sides, teal body, a green upward arrow on its face.
Row 2, column 2: a glossy four-leaf clover in green next to a small white die showing dots, tilted playfully.
Row 2, column 3: a small round birthday cake with white icing drips, small blue sprinkles and one lit candle on top.
Row 2, column 4: a fingertip tapping a chubby amber notification bell, with three short motion arcs around the tap point.
Row 2, column 5: a round purple button with a white crescent moon and two tiny stars on it.

ONE image only: a sprite sheet. Draw every item in its own grid cell, in the exact order listed (left to right, top to bottom). Each item is centred in its cell with at least 12% empty margin on every side; items never touch, overlap or cross cell borders. Same scale, outline weight and lighting for all items. Fill everything outside the items with flat solid #FF00FF magenta (no transparency, no gradient, no shadow on the background). Never use magenta or pink close to #FF00FF inside the items. No grid lines, no cell borders, no labels, no numbers, no text anywhere. Grid: 5 columns × 2 rows, each cell 256×256 px (sheet 1280×512).
```
