# 꾸미기 확장 안 · 타이틀 배경과 미르 복장

## 1. 장착과 화면 계약

기본 타이틀·로딩은 낮 화면을 사용한다. 계절 분위기는 장착한 상품의 배경과 미르 복장으로 표현한다. 판 배경과 타이틀 배경은 따로 장착한다. 미르 복장은 타이틀 전신, 대화 컷, 대응 SD 그림이 준비된 장면에만 적용하고 빠진 그림은 기본 복장으로 표시한다.

| 종류 | 빈 칸 | 예시 ID | 범위 |
|---|---|---|---|
| `title_bg` | `null`이면 기본 낮 배경 | `title_bg_spring_window` · 봄날 창가 | 타이틀과 로딩 배경 |
| `alli_outfit` | `null`이면 기본 복장 | `alli_outfit_raincoat` · 미르 우비 | 타이틀·대화·SD 미르 중 해당 그림이 있는 장면 |

코어의 일반 계정 꾸미기와 같이 `ownedCosmetics`에 보유권, `equippedCosmetics[kind]`에 슬롯별 한 개를 저장한다. 같은 종류의 다른 복장을 장착하면 교체된다. 공장 초기화와 동기화 뒤에도 유지되며 저장 버전은 그대로다. 후속 기본으로 돌아가기 버튼은 소유권을 지우지 않고 장착값만 비우는 동작으로 연결한다.

```json
{"cosmeticLoadout":{"theme":"mint_shade","title_bg":null,"alli_outfit":null}}
```

```json
{"cosmeticLoadout":{"theme":"mint_shade","title_bg":"title_bg_spring_window","alli_outfit":"alli_outfit_raincoat"}}
```

배경·복장은 점수나 P, 파일, GB, 배터리, 피버에 영향을 주지 않는다. 기본 일러스트는 즉시 표시하고, 장착 ID에 해당하는 정식 에셋이 있을 때 적용한다. 예시 ID 두 개는 샘플 보유권을 넣은 저장에서만 장착을 검증하는 값이다. 현행 `Cosmetics.offer`의 상품 목록과 구매 경로에는 올리지 않았다.

## 2. 시즌 배치와 가격 제안

28일 순환의 기존 네 품목 슬롯은 유지한다. 다음 꾸미기 시즌부터 계절별 후보를 적재하고, 한 회차에 신규 두 종류 중 한 개만 메인으로 배치한다. 예를 들어 봄 회차에는 타이틀 배경, 장마 회차에는 미르 우비를 올린다. 시즌 시작 세 품목 공개는 기존처럼 유지하며 네 번째 공개 시점을 활용할 수 있다. 구매 후 시즌이 바뀌어도 언제든 장착할 수 있다.

| 항목 | 시즌 가격 제안 | 지난 시즌 상시가 |
|---|---:|---:|
| 타이틀 배경 | 18~24조각, 봄날 창가 예시 18 | 시즌 값 +2조각 |
| 미르 복장 세트 | 24~32조각, 우비 예시 24 | 시즌 값 +2조각 |

기존 테마·카드의 18~22조각과 시즌 희귀·전설 연출의 14~16조각을 기준으로 범위를 정했다. 타이틀만 바꾸는 배경은 테마 가격과 가까이 두고, 전신·대화·SD의 여러 그림이 있는 복장은 한 단계 높인다. 첫 교환 가격과 기존 컬렉션 조건을 유지한다. 실제 공개 전에는 비공개 테스트의 4주 조각 획득과 구매 후 잔고를 확인해 새 상품 때문에 기존 첫 교환이 늦어지는지 본다.

예시 두 개는 조각으로 원하는 상품 ID를 직접 교환하는 안이다. 향후 유료 전용 꾸미기도 상품 내용을 미리 보고 확정 구매하는 형태다. 실제 출시 SKU를 정할 때 별도 승인과 복원 정책이 필요하며, 이번 변경에는 신규 Play SKU, 기존 11개 상품의 ID·가격·패스 변경이 없다.

## 3. 원본

- `ccr-9efafd3c-bh5fdz`의 `58bc2bc`, `docs/design/mascot/persona.md` 「SD 미르 vs 기본 비율 미르」의 12/4 타이틀·로딩 결정. [낮 타이틀과 변주](../design/mascot/persona.md#sd-미르-vs-기본-비율-미르-123-확정)
- `ccr-balance-port`, `core/src/main/kotlin/com/graviton94/notificationcleaner/core/Cosmetics.kt`의 `CosmeticKind`, `expansionExamples`, `offer`, `equip`. [코어 카탈로그](../../core/src/main/kotlin/com/graviton94/notificationcleaner/core/Cosmetics.kt)
