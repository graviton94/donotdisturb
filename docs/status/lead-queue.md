# 화면 세션 → 주도 세션 발주 보관함 (미전달)

> 사용자가 달라고 할 때 한 번에 전달. 그 전엔 여기 쌓기만 함. 주도 세션은 사용자 전달 전까지 이 파일을 작업 지시로 보지 않음.

## 개발 전용 fixture (성공 경로 검증용, 현재 상태 교체)
1. kind=ticket — Battery 이용권 1장 + 데이터 충분. 마지막 이용권 뒤 재탭·이중 탭 검사.
2. kind=trial — mutationTrial.status=available, 후보 1개.
3. kind=research — researchOffers 1개 + 데이터 2000 이상.
4. kind=voucher — starVouchers 1장 + targets 1개 이상.
5. kind=syncRelease — syncReleaseLimit ≥ 1.
6. kind=challenge — 일일 도전 진입 상태(성장판에서 도전 격리 확인).

## 응답 필드 요청
7. starDisplay[].chance (bool) — 확률형 앱에만 star_chance_note 붙이기. 지금은 시트 하단 공통 안내.
8. rankForStar 성공 응답 요약: fromRank, toRank, paidP(십진 문자열). 지금은 다시 읽은 레벨만 표시.
9. deckUpgrades.lines[].label (문자열) 또는 권역·카테고리 id→이름 문구표. 지금은 구성 앱의 권역/카테고리 이름을 빌려 씀.
10. ko core 문구표 누락: 성장판 백업 상점 라벨 일부(화면엔 원문이 나와 급하지 않음).
11. kind=setFire fixture — 방어(또는 연쇄 편집) 세트가 이미 장착되어 다음 밀기에서 effectSources kind=set/combination이 나오는 상태. 판 위 발동 표시를 실제 응답으로 확인하려고.

12. **패스 "게임 속도 ×N" 문구 (12-15)**: 코어에서 패스 속도는 판 전체가 빨라지는 게 아니다. 켜 둔 동안 수입은 터보·울트라 모두 최대 +80%(`min(2000, speed-1000) × 400‰`), 오프라인 정산 시간만 ×3.5 / ×8(상한 안). 상점 패스 카드와 "내 패스" 타일이 "게임 속도 ×8"이라고 써서 과장이다. 문구를 정해 주고, 화면이 보여 줄 수 있게 `activeIncomeBonusPermille`, `offlineTimePermille` 같은 값을 계약에 내 달라. 상품 구성·가격은 그대로.
13. **★ 시트 영어 제목 (12-15)**: `star-copy.v1.json`의 "App ability upgrades"가 360px 폭에서 15px까지 줄여야 한 줄에 들어간다. 더 짧은 영어 제목(예: "App upgrades")을 검토해 달라.

## 코어 세션 추후 발주 (12-16, 화면 세션 제안)
14. **성장 루트 가이드용 값 4종.** 화면이 미루 채팅으로 안내하려면 필요하다.
   - a. 환생 타이밍: `resetAdvice` {files, stalled(bool: 최근 N분 레벨·수입 증가가 기준 이하), expectedSpeedupPermille}. 미루가 "지금 새로 시작하면 파일 N개"를 먼저 말한다.
   - b. 회차 비교: 회차별 기록(Lv10/25/50 도달 경과 시간, 최고 연쇄)을 저장하고 지난 회차 값을 내준다. "지난번보다 Lv10에 4분 빨리 왔어요!"
   - c. 다음 한 수: `bestUpgrade` {kind: level|star|mutation, appId, gainPermille, cost}. 목표 칩이 '살 앱' 말고 '할 강화'도 알려 준다.
   - d. 세트 근접: `setProgress` [{setId, owned, need, missingAppIds}]. "하나만 더 모으면 세트!"
15. **미루 도전·친밀도 저장.** 화면 계획(docs/design/fun-miru-plan.md)의 도전 성공·하트·기억 기록을 세이브에 넣을 자리(`miruBond` {hearts, level, memories{}, dareStreak}). 기기 바꿔도 남아야 한다. 도전 성공 보상(12-16 사용자 결정): 하트 + 배터리 조금, 하루 한도 있음. 제안 계약: 스냅샷 `miruDareReward` {cells, leftToday}, 호출 `claimMiruDare` → {ok, cells, state}(한도·칸 수는 코어가 정함, 예: 1칸·하루 3번). 화면은 이미 이 이름으로 연결해 뒀고, 필드가 없으면 하트만 준다.

## 12-18 기기 피드백에서 넘기는 것 (화면 세션)
16. **"이 앱을 키워 볼까요?" CTA가 앱 하나 강화만 민다.** 화면은 코어가 주는 다음 행동(nextKind=upgrade, 대상 앱 1개)을 그대로 띄운다. 사용자는 이 버튼이 늘 단순 강화 하나로만 이어진다고 본다. 요청: 다음 행동 후보에 모두 강화·★·변이·덱 교체·환생을 넣고, 점수(분당 증가 permille / 비용)가 가장 높은 걸 고르게. 14-c `bestUpgrade`와 같이 하면 된다.
17. **겹샌드위치(이벤트 카드 AllHands)가 약하다.** 사용자 평가: "좋은 스킬 같지 않다". 지금은 "다음 알림 5개가 A·B·A·B·A로 와요"뿐이라 손에 잡히는 이득이 안 보인다. 수치(개수, 확률, 샌드위치 보너스 배율)를 올리거나 효과를 바꿔 달라. 화면은 바뀐 문구만 받으면 된다.
18. **일일 도전 점수 1000점 상한 제거.** `ChallengeRule.MAX_WEEKLY_POINTS`(WebSession.kt:1600 `maxWeeklyPointsPerDay`) 때문에 고레벨·고과금·저레벨이 모두 1000점에서 멈춘다. 요청: 상한을 없애거나 로그 스케일(예: 1000 × log10(P/기준+1))로 바꿔 위로 계속 벌어지게. 화면은 `g19_score_conversion` 문구와 결과 카드의 계산 줄만 맞추면 된다. 랭킹 서버 검증 범위도 같이 바꿔야 한다.
