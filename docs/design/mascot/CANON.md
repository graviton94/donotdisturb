# 미르 정본 (앱에 들어간 것만)

기준: `app/src/main/assets/game/` 에 실제로 들어가 화면에 쓰이는 파일. 여기 없는 미르 그림은 정본이 아니다.

## 1. 캐릭터 설정
- 디자인: `model-sheet-v2.png`, `character-sheet.md`
- 성격·말투: `persona.md`, 대사 `lines-v2.json` (i18n 반영됨)
- 이름: 한국어 **미르**, 영어 **Miru** (결정 기록 12-04)

## 2. 앱에 들어간 그림
| 쓰이는 곳 | 앱 파일 | 개수 |
|---|---|---|
| SD 스티커 (로딩 안내, 첫 안내, 도크 위 미르, 빈 화면 등) | `img/ui/mascot/a01~i08.webp` | 87장 (a·b·c·d·g 12장씩, e 16, h 3, i 8) |
| 대화 장면 F컷 | `img/ui/mascot-f/f11~f52.webp` | 21장 |
| 타이틀 미르 (움직이는 판) | `img/ui/mascot-live/title-v2/` (본체 + 눈·입·머리카락·손 레이어) | 13개 |
| 타이틀 미르 (정지 그림, 움직임 줄이기 설정용) | `img/ui/mascot-f/title_v2.webp` | 1장 |
| 대화 미르 (움직이는 판, 팔·눈·입·눈썹 바뀜) | `img/ui/mascot-live/rig1/` | 레이어 묶음 |
| 대화 미르 (정지 그림) | `img/ui/mascot-f/rig1.webp` | 1장 |
| 타이틀 의상 4벌 (우비, 해빙 출근, 겨울 우편, 겨울 니트) | `img/title-outfit/` 의상마다 타이틀·종아리 대화·SD 3포즈 | 20개 |
| 타이틀 배경 4장 | `img/title-bg/` | 4장 + 썸네일 |
| 로고 한·영, 말풍선 | `img/title/` | 6개 |

## 3. 정본이 아닌 것 (실험·보류, 앱에 안 들어감)
- `live/live2d/` 전부: Live2D 시도. 새 원화, 파츠 시트 9장, 다시 받기 시트, 2배 업스케일. **중단.**
- `live/rig1-v2/`, `live/rig1-hanbok/`, `live/title-v3/`: 레이어 재작업 시도. 앱에 안 들어감.
- `concept-v0.png`, `model-sheet-v1.png`, `ref-*.png`: 예전 참고 그림.

## 4. 확인이 필요한 한 가지
- 12-09 커밋 `5fd09ff` 에서 앱의 **타이틀 미르(`title-v2/` 레이어와 `title_v2.webp`)가 다시 잘린 판으로 바뀌었다**. 사용자가 승인한 기록이 없으면 그 앞 판(12-08 `f9fec13`)으로 되돌릴 수 있다.
