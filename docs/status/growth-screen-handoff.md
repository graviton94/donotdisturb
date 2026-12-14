# 12/14 성장판 화면 인계

## 1. 시작점과 소유권

저장소 graviton94/donotdisturb. ccr-balance-port의 통합 커밋 `cd4cf092d7badd99fc4a67d64cfa0da9e3c400e5`는 코어·보고서 `e048c81a`와 화면 `ce97658d`를 모두 포함한다. 이 문서를 추가한 커밋을 **한 번** 화면 브랜치에 병합한다. 기존 화면 이력이 조상이라면 fast-forward가 가능하다. SHA를 고정하고 작업 중 주도 브랜치의 다음 실험을 함께 가져오지 않는다. 이미 병합한 경우 다시 패치하지 않는다.

|담당|이번 작업에서 쓰는 곳|경계|
|---|---|---|
|화면 세션 · ccr-9efafd3c-bh5fdz|tools/game-page/ 화면·언어·생성기·테스트, 생성된 app/src/main/assets/game/, docs/status/screen.md|사용자에게 보이는 흐름과 접근성, 기존 화면 회귀|
|화면 세션 · 이번 연결 전용|app/src/main/java/com/graviton94/notificationcleaner/GameBridge.kt|호출 인자 전달·저장·테스트용 규칙 선택만. 서버·영수증 검증·가격·운영 기본값 변경 금지|
|주도 세션 · ccr-balance-port|core/, tools/economy-sim/, docs/balance/, docs/content/star-*.v1.json, docs/status/lead.md, 서버·호스트 나머지|복수 덱·장기 소비 실험은 별도 진행. 인계 API를 바꾸거나 화면·브리지·생성물을 동시에 편집하지 않는다|

요청할 필드가 있으면 screen.md 맨 위에 호출명, 재현 상태, 필요한 값과 단위를 적는다. 화면에서 경제식이나 지급 결과를 추정하지 않는다. 기존 [역할 문서](rnr.md)와 [상태 기록](README.md)은 유지한다. 각자 자기 브랜치만 쓰고 [skip ci]를 붙인다. CI·APK·AAB·PR·배포는 별도 요청 전까지 보류한다.

## 2. 읽을 순서

아래 상대 경로는 전부 이번 인계 커밋 기준이다.

1. [release-audit.md §1~4](../balance/release-audit.md)에서 전환 보류 이유와 일반 투자·목표 투자 차이를 읽는다. 첫 조합이 1~2단계 남은 28/40은 안내 후보 상한이다. 실제 플레이어 전환율이나 달성 예정일로 표시하지 않는다.
2. [growth-v1.md §1](../balance/growth-v1.md), [relay.md §1](../balance/relay.md), [set-routes.md §1~2](../balance/set-routes.md)에서 회차 P, 계정 ★, 장착, 변이, 교체 손실을 구분한다.
3. [api-changes.md](../balance/api-changes.md) ‘성장 통합 1차’ §1~3 → ‘★ 설명과 구매 계약’ §1~3 → ‘후반 계단’ → ‘첫 방어와 복합 덱’ §1~2 → ‘연쇄 편집’ → ‘성장판 소모품 확인’ §1~3. 중복은 위쪽 최신 계약 우선. [공통 문구](../content/star-copy.v1.json)와 [앱별 설명](../content/star-effects.v1.json)은 원본 그대로 읽어서 언어별로 연결한다.
4. 실제 구현은 core/src/main/kotlin/com/graviton94/notificationcleaner/core/ 아래 WebSession.kt, DevServer.kt의 route 분기, StarContract.kt, ItemContract.kt, StarPlans.kt 순이다. 같은 패키지의 core/src/test/ 아래 GrowthEditionTest.kt, ItemContractTest.kt를 거부·재전송 사례로 사용한다.

## 3. 1차 납품 · 구매와 보존

- [ ] JVM 개발 서버로 먼저 확인한다. 운영은 live()를 그대로 유지한다. Android에서 실험 진입을 만들 경우 개발 전용 명시적 선택, 운영 저장·클라우드와 격리, 첫 생성·wipe·복원 동일 규칙 세 조건이 모두 필요하다. 분리가 안 되면 Android 활성화는 보류하고 연결 코드만 준비한다.
- [ ] growthEdition=1에서만 새 경로를 사용한다. 구판과 일일 도전에서 필드가 없을 때 기존 동작을 유지한다. P 강화 상한, 다음 자격, ★ 전후 고유 효과, 조건 변화, 계단까지 남은 단계를 구분한다. 일괄 수입 배수 문구는 성장판에서 제거한다.
- [ ] rankForStar(app,quoteId)는 P만 지출한다. 이후 bm을 다시 읽어 premium(app,voucher,targetStar,quoteId)을 별도 확인한다. voucher는 0 또는 1만 허용한다. 결제 수단별 견적을 바꾸어 쓰지 않는다. 완료 카드는 starReceipt로 그린다.
- [ ] 상점과 방전 도움말 모두 buyItem(item,quoteId)을 사용한다. itemOffer의 ticket/data, costData, canUse, reason을 읽고 itemReceipt로 확정한다. passValues.overclockCounted가 false면 구독과 겹치는 시간을 다시 가치에 더하지 않는다.
- [ ] GameBridge.callLocked에서 변경 요청이 저장 대상인지 확인한다. 누락·만료·재전송·응답 유실 때 현재 상태를 먼저 조회하고 다시 확인한다. 자동 재요청·자동 구매·자동 장착 금지. 사용자에게 무슨 자산이 실제로 바뀌었는지 보여 준다.

## 4. 2차 납품 · 덱과 환생

- [ ] nearStarSet은 첫 조합까지 남은 ★ 단계다. 강화권 개수나 즉시 구매 가능 판정에 쓰지 않는다. readyStarSets는 장착 후보이며 덱 시트에서 현재 덱으로 deckPreview를 호출한다. starPlans, starCombinations, preparation, preview, sustainPreview, lost, lostSustain, lowerBasePower를 실제 응답에 있을 때만 사용한다. 교체 전후를 비교하고 확인 후 setDeck을 호출한다.
- [ ] relay·cascade·ignition·firewall과 심화, 실제 정산에 반영된 효과를 구분한다. 덱 P 강화는 buyDeckUpgrade(id,rank,n,run)이다. 새 회차에는 초기화된다.
- [ ] startMutationTrial(app), researchMutation(app)을 분리한다. 연구 조건, 남은 체험, 동료 미장착 상태를 구분하고 자동 연구하지 않는다.
- [ ] 기본 유지와 선택 재배치를 구분한다. reset·syncConfirmed·syncWithUpgrade에 선택이 있을 때만 generation, stars, mutation을 보낸다. DevServer.kt의 파싱과 동일하게 처리하고 기존 동기화 견적과 유실 복구를 보존한다. 이후 assignPrestigeStar(generation,id,app), assignPrestigeMutation(generation,grade,app)을 연결한다. 회차 재구매와 계정 보유권을 구분한다.
- [ ] 복수 덱 저장 슬롯, 신규 변이, 신규 가격·수량은 미확정이다. 별도 화면이나 하드코딩을 만들지 않는다.

## 5. 검증과 회신

저장소 루트에서 JVM 개발 서버 한 개로 진행한다. 화면 변경 후 생성물도 같이 커밋한다.

```sh
python3 tools/game-page/build.py
./gradlew --offline -p core run --args="serve 8765 ../app/src/main/assets/game --growth-v1"
```

개발 서버 전용 /api/growthFixture?kind=first, set, mutation을 **각각 새로** 읽는다. first는 시계 ★1 직전, set은 방어 조합 장착 직전, mutation은 앱 레벨 80으로 일부 자격이 미달된 상태다. 완료 가능 상태로 오해하지 않는다. 부재한 양성 사례는 별도 fixture를 요청한다. 운영 치트나 테스트용 재화 지급은 추가하지 않는다.

한·영 360px, 동작 줄이기, 구판 회귀, 도전 격리, 이중 탭, 최종 이용권 후 재탭, 방전 도움말, 재실행, 환생 전후와 오래된 견적을 검사한다. 브라우저에서 확인한 것과 Android에서 확인하지 못한 것을 구분한다. 각 납품마다 screen.md 맨 위에 기준 SHA·화면 SHA·통과/실패·재현 명령·미검증·요청 필드를 적는다. 1차 완료 후 답변을 기다리지 않고 2차를 이어간다.
