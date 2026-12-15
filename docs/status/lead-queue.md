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
