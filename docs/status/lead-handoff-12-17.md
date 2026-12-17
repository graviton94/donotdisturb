# 주도(코어) 세션에 넘길 발주 — 12-17 정리본

원문과 세부 계약은 docs/status/lead-queue.md (번호 그대로). 이 장은 우선순위만 묶은 요약이다. 상품 ID·가격·패스 구성은 바꾸지 않는다.

## 1순위 · 지금 화면이 기다리는 것
- **15. 미루 도전·친밀도 저장** — 세이브에 `miruBond {hearts, level, memories{}, dareStreak}`. 도전 성공 보상은 하트 + 배터리 조금(하루 한도). 제안 계약: 스냅샷 `miruDareReward {cells, leftToday}`, 호출 `claimMiruDare` → `{ok, cells, state}`. 화면은 이 이름으로 이미 연결돼 있고, 필드가 없으면 하트만 준다.
- **12. 패스 "게임 속도 ×N" 문구** — 실제로는 켜 둔 동안 수입 최대 +80%, 오프라인 정산 시간만 ×3.5 / ×8. 지금 문구가 과장이다. 문구를 정하고 `activeIncomeBonusPermille`, `offlineTimePermille`를 계약에 내 달라.

## 2순위 · 성장 가이드(미루 채팅 안내)용 값
- **14a** `resetAdvice {files, stalled, expectedSpeedupPermille}` — 환생 타이밍
- **14b** 회차별 기록(Lv10/25/50 도달 시간, 최고 연쇄)과 지난 회차 값
- **14c** `bestUpgrade {kind, appId, gainPermille, cost}` — 다음 한 수
- **14d** `setProgress [{setId, owned, need, missingAppIds}]` — 세트 근접

## 3순위 · 문구·응답 보강
- 13. ★ 시트 영어 제목 짧게(예: "App upgrades")
- 7. `starDisplay[].chance` · 8. `rankForStar` 성공 요약 · 9. 덱 강화 줄 이름 · 10. ko 문구표 누락

## 4순위 · 개발 전용 fixture (검증용)
- 1 ticket · 2 trial · 3 research · 4 voucher · 5 syncRelease · 6 challenge · 11 setFire
