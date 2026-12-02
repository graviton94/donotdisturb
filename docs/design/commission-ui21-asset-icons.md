# 발주서 UI 21. 자산 아이콘

받으면 `docs/design/ui-assets/asset-icons/`에 시트 그대로 넣어 주세요. 자르기·배경 제거·192px 변환은 화면 세션이 합니다.

| # | 파일 | 어디에 |
|---|---|---|
| 1 | asset-level | 레벨 |
| 2 | asset-apps | 앱 |
| 3 | asset-upgrade | 강화 |
| 4 | asset-deck | 덱 |
| 5 | asset-title | 칭호 |
| 6 | asset-paid | 유료 구매 |
| 7 | asset-best-hit | 최고 한 방 |
| 8 | asset-best-chain | 최고 연쇄 |
| 9 | asset-resets | 초기화 횟수 |

## 붙여 넣을 프롬프트

```
ONE image only: a sprite sheet. Draw every item in its own grid cell, in the exact order listed (left to right, top to bottom). Each item is centred in its cell with at least 12% empty margin on every side; items never touch, overlap or cross cell borders. Same scale, outline weight and lighting for all items. Transparent background; if transparency is impossible, fill everything outside the items with flat solid #FF00FF magenta. No grid lines, no cell borders, no labels, no numbers, no text anywhere.

Grid: 3 columns × 3 rows, each cell 384×384 px (sheet 1152×1152).

Style: Sticker-style game icon. Thick dark ink outline #1A0E06 (about 5% of icon width), rounded corners. Hard drop shadow in the same ink colour offset straight down about 4%, no blur. Fill with a vertical two-colour gradient (light top, rich bottom) plus one glossy highlight shape at the top left (white 25-35%). Light from the top left, slightly chubby bevelled volume. No realistic texture, no noise, no glow. No letters, numbers, emoji or logos. Do not imitate real brands (battery makers, carriers, app stores). Must stay recognisable by silhouette at 48 px. Keep size, outline weight and angle consistent within a set. Subject centred inside an 80% safe area.

Icons for things the player owns, shown next to the existing currency icons (P coin, backup file, GB cloud, data bars). Same sticker style, scale, outline and lighting as that currency set.

Items, left to right, top to bottom:
1. a rounded shield badge with three rising bars on it, blue gradient
2. four small rounded app tiles in a 2x2 grid, slightly fanned, each a different pastel colour
3. a chunky upward arrow on a round green badge
4. three playing cards fanned out, front card purple with a simple star mark
5. a name ribbon banner with folded tails, gold
6. a payment card in front of a small paper receipt, teal card
7. a gold trophy cup with a small spark at the rim
8. three linked chain rings with a small lightning bolt, orange
9. two curved arrows forming a circle around a small phone, magenta
```
