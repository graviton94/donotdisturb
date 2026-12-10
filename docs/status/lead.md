# 주도 세션 상태 기록 (최신이 위)

- 이 커밋 · 쿠키크러쉬·에어방앤방·나머지 4종 분리 시험과 화면 `29a79ec` 회신 검토 · 코어 267개, 판 30시드·진행 140계정 대조, 두 단독 후보 모두 터보 마지막 앱 5→4/8로 운영 보류, 터보 시드 1은 Lv85 틱특 복제 변경부터 분기 · 화면 세션 요청은 `syncOffer`의 초기화 완료 진입과 확정 통신 실패 뒤 수동 복구, 다크 모드 검수. [효과 단독 대조 §1–5](../balance/app-effect-isolation.md) · [화면 회신 원문과 답장 §9](../balance/post-reset-sync.md#9-화면-회신-검토와-답장)

- 이 커밋 · 화면 `29a79ec2` 병합 후 앱 68종 전수 대조, 한·영 설명 8·28개 수정, 역할이 겹친 6종 코어 파일럿 추가 · 코어 267개와 기준 덱 CSV 바이트 대조 통과, 쿠키크러쉬 Lv91 발동 18→30/30·폭발 중앙 +3, 84일 터보 마지막 앱 2→0/2로 일괄 적용 보류 · 화면 세션 요청은 다음 정규 화면 빌드에서 설명 데이터 반영. `appSetup`은 파일럿 검수에만 필요. [전수 판정·수식·재현 §1–5](../balance/app-effect-refresh.md) · [화면 필드](../balance/api-changes.md#앱-효과-후속-수-파일럿)

- 이 커밋 · 조작 덱에서 앱을 한 칸씩 교체해 30개 시드로 재생, 큐글맵스 실제 교차 합체 표식 추가 · 코어 260개와 기존 덱 재생 CSV 바이트 대조 통과, Lv126 큐글맵스 유지 시 물리 폭발 +52.5, 배다른민족은 밀기 +40.5, 쿠키크러쉬는 물리 폭발 30/30 동일 · 화면 세션은 기존 폭발 효과 배열의 `maps`를 필요할 때 읽을 수 있음. [덱 대조 §5](../balance/app-effect-followup.md#5-조작-덱에서-한-앱씩-교체) · [비트 계약](../balance/api-changes.md#v12-낙하-연쇄)

- 이 커밋 · 캔디런 4번째 밀기 반환 수정, 아마좀 재증폭 분리 파일럿과 실제 판 덱 대조 추가 · 코어 260개 통과, 터보 시드 4 마지막 앱 57.33일→분리만 미구매→후기 경로 결합 49.00일, Lv126 조작 덱 물리 폭발 212→500 · 화면 세션 요청 없음. [효과·덱 대조 §1–3](../balance/app-effect-followup.md)

- 이 커밋 · 화면 `4c7a6ed` 병합. 화면 회신의 복귀 판 4개·`paneltest`·`costest`·`dndtest` 통과와 계측 일치 조건 확인 · 병합 후 복귀 13개·연쇄 5개·동기화 견적 10개 통과 · 화면 세션 요청은 다음 동기화 견적 연결 때 `canResetForFilesNow=false`인 판과 이미 본 `quoteId`의 재확인 흐름을 함께 확인. [화면 12/10 원본](screen.md#1210-방전-복귀-검수-판-4개--판-읽기-결과-대조-코어-976b23f9-인계) · [견적 계약](../balance/api-changes.md#파일을-쓰고-한-판-더-진행하는-견적)

- 이 커밋 · 지금 GB 동기화와 기존 파일로 한 판 더 가는 선택을 실제 견적으로 연결 · 코어 258개와 15개 저장 짝 재생, 벽 51→171분, 7일 GB는 즉시 동기화 13승·2동, 신규 P는 파일 경로 9승 · 화면 세션 요청은 현재 검수 뒤 `syncPlan.backupInvestmentsNow`·`backupAlternative`·`maxAdditionalGbThisCycle` 비교 표시. [재생 §8](../balance/post-reset-sync.md#8-같은-저장에서-지금-동기화와-파일-투자) · [예시 JSON](../balance/api-changes.md#파일을-쓰고-한-판-더-진행하는-견적)

- 이 커밋 · Android 복귀 목표 조회·삭제 연결, 정산 뒤 목표 전달, 브라우저 QA 전용 판 4개 · 화면 `875dc09` 병합 `469aed6`, 코어 257개와 JVM HTTP 통과, Android 컴파일은 기존 Kakao SDK 403 · 화면 세션 요청은 4개 판으로 복귀 안내 검수, `paneltest` 시드·상점 버튼 확인, `costest` 기본 탭 선택. [통합 판정 §5](../balance/battery-return-play.md#5-화면-통합-검수) · [재현 주소](../balance/api-changes.md#통합-검수용-복귀-판)

- 이 커밋 · 낙하 연쇄·중첩 환생·복귀·시즌 수집의 공개 원본 대조와 첫 수만 알려 주는 판 읽기 코어 신호 · 코어 255개 통과, 같은 판 두 수 재생에서 물리 폭발 27/41→34/41(정확한 두 번째 수를 고른 경우) · 화면 세션 요청은 `state.chainReading`의 첫 줄과 준비된 두 앱을 강조하고 실제 노출·후속 성공을 분리 집계. [비교작·재생 §1–3](../design/comparable-game-benchmarks.md) · [필드·예시](../balance/api-changes.md#판-읽기-단계)

- 이 커밋 · 첫 방전 시 다음 해금 앱 보존, 충전 복귀에서 즉시 구매·한 수 구매·선택 연쇄 단서 코어 연결 · 코어 254개와 JVM HTTP 실구매 통과, 첫 방전 목표 9/16→16/16, 45초·90초·15분 구매 짝 재생 시각 유지 · 화면 세션 요청은 `resumeGoal`·`resumeBatteryGoal`과 목표 선택 저장 연결. [재생과 인계 §2–4](../balance/battery-return-play.md) · [필드·예시](../balance/api-changes.md#복귀-목표와-실제-판의-한-수)

- 이 커밋 · 공개 증분 게임과 계산 라이브러리 4개 원본의 가격·환생·원장·상품 구현 대조 및 시너지 정수 계산 재사용 · 코어 250개 통과, 42일 10계정 출력 71/71 일치, 프로파일러 없이 26.002→24.548초 · 후속 경제 실험은 같은 저장의 목표 도달·소각·시간 차이를 함께 판정. [공개 근거와 성능 §1–4](../balance/open-economy-benchmark.md)

- 이 커밋 · 핵심 게임성 개발 순서를 첫 방전·복귀 → 판 읽기 → 해금 → 회차 선택 → 과금으로 갱신 · 기본 무과금 8시드 × 2입력 × 7일에서 첫 폭발 16/16이 15초 안, 첫 10분 진행 공백 120초 초과 13/16, 선도작 4종 제작자 소스 대조 · 화면 세션 요청은 1차 복귀 비교에 `batteryGoal`과 `nextActions`의 연결 상태 확인. [근거·우선순위·검수 §1–4](../design/core-design-roadmap.md)

- 이 커밋 · 동기화 견적과 일반 클라우드 상점에 영구 강화의 실제 전후 값 제공 · 코어 249개, 충전 55.5초→53초·이벤트 Lv6 슬롯 1→2·실효 없는 한도 표시 검증 · 화면 세션 요청은 `effects` 비교값과 `effectUnavailable`을 카드에 반영. [검증 §7](../balance/post-reset-sync.md#7-gb로-사는-영구-강화의-실제-효과) · [키·단위·예시](../balance/api-changes.md#영구-강화-효과-미리보기)

- 이 커밋 · 확인한 동기화 견적에 지워질 진행을 묶어 새 앱·백업 강화가 오래된 확인으로 사라지는 것을 방지 · 코어 246개와 JVM HTTP 오래된 견적·정상 저장·재전송 검사 통과 · 화면 세션 요청은 `syncPlan.quoteId`를 `syncConfirmed` 또는 `syncWithUpgrade`에 전달하고 `sync_requote`에 새 견적 표시. [재현 §6](../balance/post-reset-sync.md#6-확인-이후-새-진행-보존) · [최신 필드와 예시](../balance/api-changes.md#동기화-확인-견적과-영구-강화)

- 이 커밋 · 동기화 전에 사라질 자원과 살 수 있는 영구 강화를 견적 내고 선택한 1개와 함께 한 번에 정산 · 코어 243개 통과, 168일 원장의 반복 195건 중 155건이 회차 상한 · 화면 세션 요청은 동기화 카드의 `syncPlan`·`syncWithUpgrade` 연결과 기존 `sync` 선택 유지. [근거 §5](../balance/post-reset-sync.md#5-후속-구현--영구-강화까지-보고-동기화-선택) · [필드와 예시](../balance/api-changes.md#동기화-확인-견적과-영구-강화)

- 이 커밋 · 초기화가 반복 동기화 잠금을 푼 순간 `reset()`에 `syncOffer.gb`·`gbShort` 제공 · 코어 240개, 168일 짝 대조 정체일 10/280→0/280, 첫 진행 관측 50개 시각 일치 · 화면 세션 요청은 초기화 완료 카드에서 안내를 읽어 기존 동기화 확인으로 연결. [결과 §3·재현 §4](../balance/post-reset-sync.md) · [예시 JSON](../balance/api-changes.md#초기화-직후-동기화-안내)

- 이 커밋 · 닫힌 회차의 실제 후반 연쇄 수입을 환생 후 물리 연쇄에 계승하는 후보 · 코어 239개, 실제 Lv126 저장의 마지막 앱 재구매 53분42초→40분, 168일 짝 대조 정체 26→10일, 잔여 10일 모두 초기화 뒤 다음 세션 동기화 · 운영 기본값 유지, 화면 세션 요청 없음. [결과 §1–3·재현 §4](../balance/prestige-carry-pilot.md) · [파일럿 필드](../balance/api-changes.md#후기-환생-계승-수입-파일럿)

- 이 커밋 · 다음 앱 관문 연쇄 정산과 마지막 앱 구매 이후 10랭크 연계 수입 · 코어 237개, 168일 짝 대조에서 84일 마지막 앱 5/10→10/10, 마지막 앱 이후 계단 구매 1,049/1,050일, 환생 뒤 정체 26/280일로 파일럿 유지 · 화면 세션 요청 없음. [결과 §1–3·재현 §4](../balance/late-growth-loop.md) · [파일럿 필드](../balance/api-changes.md#후기-성장-통합-후보)

- 이 커밋 · 터보·울트라 동일 저장 지급과 4시드 환생 선택 대조, 실제 환생 지급 견적 추가 · 코어 235개, 울트라 두 정책 모두 3/4 앞섬, 같은 저장 동기화 지급 1,400→3,200 GB · 화면 세션 요청은 초기화·동기화의 받을 양 표시에 `state.prestigePayout` 사용. [결과·재현 §1–4](../balance/pass-choice-audit.md) · [예시 JSON](../balance/api-changes.md#실제-환생-지급-견적)

- 이 커밋 · 물리 3폭발 입력을 누적해 후기 앱 해금을 한 레벨씩 여는 코어 후보 · 테스트 234개, Lv91 실제 저장에서 24회 안으로 텔레그림 22분 44.5초에 구매, 5프로필 시드 4에서 마지막 앱 전원 구매, 울트라가 터보보다 2.831일 늦어 운영 기본값 유지 · 화면 세션은 파일럿을 붙일 때만 `lateChainGoal`과 `lateChainPaidP` 계약 참고. [판정 §1–4 및 재현 §5](../balance/late-chain-goals.md) · [계약](../balance/api-changes.md#후기-연쇄-목표-파일럿)

- 이 커밋 · Lv91–124 지급 추적과 아마좀 보너스 제한 파일럿 · 코어 230개, 터보 4의 Lv94→124 상승 입력 25번 중 21번에 아마좀 추가금, 제한 시 최고 Lv166→95로 기본값 유지 · 화면 세션 요청 없음. [원인·판정 §1–3 및 재현 §4](../balance/late-income-feedback.md)

- 이 커밋 · 교환·필터·차단 독립 실행, 의뢰 보상 저장, 차단 권장 시점과 필터 다음 계단 응답 · 코어 229개, 실제 후기 저장 0/30칸 차단 행동 11/55회와 전 갈래 Lv91 확인 · 화면 세션 요청은 차단 시점 안내와 독립 시험 옵션 적용. [후기 대조 §6](../balance/board-tools-pilot.md#6-후기-저장에서-독립-사용과-차단-시점-비교) · [호출과 필드](../balance/api-changes.md#알림-자리-교환과-스팸-차단-파일럿)

- 이 커밋 · 후기 자리 교환, 필터 확률 계단, 3분 차단을 코어와 JVM 개발 서버에 연결 · 코어 228건, 이중 접점 41/48에서 기존 밀기 이상 폭발, 차단 중 스팸 종료 0과 실제 지급 P 중앙 +14.47% · 화면 세션 요청은 파일럿에서 이중 접점 표시와 `swapped`·`spamBlocked` 재생. [플레이·계측 §1–5](../balance/board-tools-pilot.md) · [호출 계약](../balance/api-changes.md#알림-자리-교환과-스팸-차단-파일럿)

- 이 커밋 · 복구 의뢰 두 종류를 본편 코어와 JVM 개발 서버에 연결 · 코어 224건, 실제 저장에서 진행 복원과 1회 지급 확인, 15·30분 재생에서 의뢰가 후반 진행·덱을 바꾸지 않아 파일럿 유지 · 화면 세션 요청은 파일럿 UI가 필요할 때만 계약 사용. [실행·판정 §5](../balance/recovery-jobs.md#5-구현-결과와-판정) · [API](../balance/api-changes.md#후기-복구-의뢰-파일럿)

- 이 커밋 · 터보 4의 60일 짝 재생과 후기 복구 의뢰 제안 · 28~57일 회귀 19건 시각 일치, 목표 앱은 현행에서 해금 즉시 구매, 강화 파일럿에서 Lv124 미해금 · 화면 세션 요청 없음. [설계·추적 §1–4](../balance/recovery-jobs.md)

- 이 커밋 · 전체·권역·시너지 P 강화 파일럿과 목표 앱 우선 추천을 코어·개발 서버·시뮬에 연결 · 코어 219건, 실제 10단계 차감·저장·환생 검증, 광고 6 역전 복구와 터보 4 마지막 앱 미도달 확인 · 화면 세션 요청은 시험용 견적·구매 연동이며 운영 활성화 보류. [실행·판정 §6–7](../balance/deck-upgrade-purchase-design.md#6-코어와-개발-서버-구현) · [필드 계약](../balance/api-changes.md#회차-덱-강화-파일럿)

- 이 커밋 · 환생 뒤 앱 매입과 전체·권역·시너지 강화가 같은 P를 경쟁할 때의 추천·가격·계단 설계 · 기존 84일 후퇴 원장 대조와 목표 도달식 검산 · 화면 세션 요청 없음. [P 구매 설계 §1–5](../balance/deck-upgrade-purchase-design.md)

- 이 커밋 · 환생에서 별과 변이를 회수해 다음 덱에 재배치하는 코어 파일럿 · 코어 215개 통과, HTTP에서 별·변이를 다른 앱에 배정하고 서버 재실행으로 복원 확인 · 화면 세션 요청은 환생 선택과 교환권 보관함 연결, 운영 전 다중 기기 저장 충돌 검수. [정책·검사 §4](../balance/prestige-deck-exchange.md#4-코어-파일럿-적용-범위) · [API](../balance/api-changes.md#환생-별변이-교환권-파일럿)

- 이 커밋 · JVM 개발 서버에서 무료 변이 체험 시작·저장·재개, 선택 전 덱의 앱별 시너지 전후 제공 · 노블록스·포크몬 고 실제 HTTP 밀기 30회씩과 두 차례 재실행, 코어 210건 통과 · 화면 세션 요청은 체험 선택에 `categorySynergyChanges`를 표시하고 시작 버튼에서 `startMutationTrial` 호출. [시험 결과 §3](../balance/deck-scope-release-report.md#3-다음-단계의-비공개-시험-인계-준비) · [API와 재현](../balance/api-changes.md#비공개-시험-변이-체험)

- 이 커밋 · 덱 강화 개방·강도·중첩 및 84일 출시 대조, 저장되는 변이 체험 코어 · 40계정에서 월간 5→6/8, 터보 4→3/8, 울트라 8→7/8로 덱 강화 보류 · 코어 210개 통과 · 화면 세션 통합 요청으로 시험 빌드 `startMutationTrial` 연결과 계정 동기화 검수 기록. [장기 판정 §1–4](../balance/deck-scope-release-report.md) · [변이 체험 API](../balance/api-changes.md#비공개-시험-변이-체험)

- 이 커밋 · 미루 2D 라이브 대표 전신 한 장을 병행 세션 과제로 등록 · 사용자 요청 시 주도 작업 현황과 함께 통합 인계 프롬프트에 포함. [병행 인계 대기 §1](parallel-handoff-queue.md)

- 이 커밋 · 환생 일정 고정·재구매 우선 비교, 초반 보존 계단, 같은 P 예산의 덱 강화 및 무료 변이 시험 · 코어 206개 통과, 재구매 기준 환생 미실행 17→12, 혼합·권역·기능 각 4/4 우세, 변이 6쌍 중앙 +20.3% · 운영 활성화 보류, 화면 세션 요청 없음. [교차 검증 §1–5](../balance/app-upgrade-crossover-report.md)

- 이 커밋 · 10단계 수입, 덱 단위 P 강화, 환생 재배치를 격리 코어로 221회 검증 · 코어 205개 통과, 전체 곡선 35%에서 월간 마지막 앱 5→2/8, 후기 전용은 월간/울트라 각 3/3 유지, 교환 권리 보존 위반 0 · 운영 활성화 보류, 화면 세션 요청 없음. [격리 검증 §1–4](../balance/app-upgrade-pilot-report.md)

- 이 커밋 · 환생 시 같은 티어 별·같은 연구 등급 변이 재배치 및 전체·권역·시너지 P 강화 후보 · 현행 환생 보존 경로와 별 가격 차 대조, 정책별 시뮬과 화면은 미착수 · 화면 세션 요청 없음. [환생 재배치와 P 강화 §1–3](../balance/prestige-deck-exchange.md)

- 이 커밋 · P 앱 강화 10단계 수입 계단, 별의 수입·고유효과, 변이의 덱 시너지 역할을 사용자 방향으로 기록 · 현행 코어 계단·별 효과 경로 대조, 세부 수치와 세이브·성장 검증은 후보 단계 · 화면 세션 요청 없음. [앱 강화 세 층 §1–3](../balance/app-upgrade-layers.md)

- 이 커밋 · ★5 이후 앱 변이, 합동기·피버 개조 등 최종 강화 후보 설계 · 현행 기능 보너스·태그·상한 산술 대조, 노블록스/포크몬 고의 실정산과 덱 다양성은 격리 실험 대상 · 화면 세션 요청 없음. [최종 강화와 변이 §1–3](../balance/endgame-app-mutations.md)

- 이 커밋 · 시즌 파츠 64조각과 주간 상위권 보상, 지난 미루 현금·조각 경로를 설계 · 112일 40계정 재생에서 반복 시즌 일반 참가 풀세트 0/120, 상위 10 120/120, 중앙 잔여 24 · 화면 세션 요청은 운영 확정 시 조각 수급과 두 취득 경로 안내. [예산과 보관소 §1–4](../balance/season-piece-budget.md)

- 이 커밋 · 데이터 성장 소비·조각 인게임 꾸미기·현금 시즌 미루 카탈로그 재편 후보 · 현행 조각 원장과 타이틀·전신 대화·SD 장착 경로 대조 · 화면 세션에는 선택형 미루의 방과 전신 1장 연출 실험을 후보로 인계. [재편안 §1–4](../balance/season-commerce-and-miru-visibility.md)

- 이 커밋 · 현행 출시 앱 68종의 ★ 가격을 전수 계산하고 30일 수급과 대조 · 전체 ★5 224,105 데이터, 선택권 136장 사용 시 190,460, 주력 ★5 이후 수급은 추가 검증 · 화면 세션 요청 없음. [전수 계산 §1–3](../balance/data-content-inventory.md)

- 이 커밋 · 데이터 지급원과 당월 패스/지난 세트 취득 비용 비교 · 84일 40계정 자료, 30일 수급 및 90개 결제 조합 검산 · 새 지급과 행사 할인은 후보. [수급·보관소 가격 §1–4](../balance/data-supply-and-archive-pricing.md)

- 이 커밋 · 첫 충전과 대용량 할인 효과를 분해하고 84일 40계정 스와이프 196만 회로 배터리 행동 가치 측정 · 2,400개 고가 충전은 검증 후보, 스와이프의 도약 기반 원화 환산 불합격 · [가격·스와이프 검증 §1–3](../balance/data-pack-and-swipe-value.md)

- 이 커밋 · 현금 기준 단가, 각 재화의 대체 비용, 실제 성장 시간으로 가격표를 정하는 순서와 사례를 기록 · 현행 단가·예시 산술 검산 · [가격 산정 §6](../bible/17-value-standard.md#6-재화와-상품의-가격을-정하는-순서)

- 이 커밋 · 첫 데이터 단품 공통 1회에 6종 모두 전량 ×2 지급, 일반 충전은 자유 소비 수단으로 효율표·Play 상품 원본 갱신 · 화면 세션 요청 첫 충전 안내에서 단품 공통 1회와 팩별 실제 지급량 표현. [API 변경](../balance/api-changes.md#데이터-단품-첫-충전-두-배) · [효율표 §3](../bible/17-value-standard.md#3-현행-상품의-같은-잣대-비교)

- 이 커밋 · 데이터 단품 공통 1회 첫 충전과 패키지·패스의 환산 총효율을 명문화 · 패키지/패스 선구매 뒤 데이터 단품 지급 경로 교차 검증 · [상품 효율 §1·§3–4](../bible/17-value-standard.md)

- 이 커밋 · 무료 첫 진행→Lv5·10 특전→월간 광고 없이 수령→구독 교체/미루 갤러리 연결 · 첫 충전 경쟁값과 중복 소유·정산 조건 검산, 출시 전 비교 후보 · [단계별 상점 §12](../bible/17-monetization.md#12-첫-플레이부터-시즌-소장까지) · [갤러리](../design/cosmetics/gallery.md)

- 이 커밋 · 84일 40계정 13,440세션에서 P 구매 공백과 동기화 복구 분리 · 공백 1,762건 중 1,491건 P 부족, 같은 판에 배터리 15칸을 넣은 4쌍은 구매 개선 0건 · [현행 재생 §1–4](../balance/economy-stalls.md)

- 이 커밋 · 전담 경제의 출시 기준과 강화 견적권의 반복 기회 검증 · 84일 40계정, 120기간과 119회 대표 재생, 단축 중앙 3초·완성 덱 기회 0건 · 견적권 채택 보류. [경제 바이블 §9](../bible/04-economy.md) · [재생 보고 §1–3](../balance/upgrade-quote-census.md)

- 이 커밋 · 시간 도약 120행과 강화 견적권 30행 짝 재생 · 도약 유료 37건의 구간 단축 중앙 0초, 견적권 후반 후보 4건 중 하나가 활성 14분 51초 단축, 재실행 15행 일치 · 판매·화면 연결 보류. [재생 보고 §1–6](../balance/warp-purchase-pilot.md)

- 이 커밋 · P→데이터→원화의 공통 단가와 자유 데이터·확정 구성·실사용 효용 기준 수립 · 현행 11개 상품 표와 기준 CSV 검산, 신규 효용은 시뮬 전 · [상품 효율 §1–5](../bible/17-value-standard.md)

- 이 커밋 · 구독 데이터의 ★ 집중도를 원장으로 검산하고 다음 앱·강화에 연결되는 반복 소비 3종을 설계 · 신규 효과 시뮬 전 · [반복 소비 §1–4](../bible/17-repeat-spend.md)

- 이 커밋 · 미루 기본/시즌 정본 분리와 컷별 발주 양식, 단일 컬렉션 등급 가격 후보와 상위 배속 시뮬 비교를 기록 · 기존 시드 수치·문서 링크 검산, 신규 가격 및 가속은 검증 전 · [시즌 발주 §1–4](../design/mascot/season-art-commission.md) · [패스 비교 §6](../bible/17-season-pass.md)

- 이 커밋 · 광고 제거·시즌 세트를 구독 계층 하나에 통합하고 월세트를 독립 장착 8종으로 세분화 · 12개월 96종, 단품 합계와 세트 가산 검산 · 화면 세션 요청 없음. [시즌 패스 설계 §1–5](../bible/17-season-pass.md)

- 이 커밋 · 계절별 콘셉트와 월간 시즌 패스 12세트·보관소 가격·미루 발주 범위를 설계 · 12개월/36종과 가격·누적 가산 검산, 밸런스 및 판매 검증 전 · 화면 세션 요청 없음. [시즌 패스 설계 §1–5](../bible/17-season-pass.md)

- 이 커밋 · 영구 복구 슬롯을 고가 패스의 재구매 할인 후보로 대체하고 소장·세트 영구 가산 설계 · 문서 링크와 계산 검산, 효과 검증 전 · 화면 세션 요청 없음. [수익화 후속 §1–4](../bible/17-monetization-followup.md)

- 이 커밋 · 후반 확정 과금 후보 3종과 한계효율 검증 기준 설계 · 문서 링크·diff 검사, 가격과 효과는 검증 후보 · 화면 세션 요청 없음. [후반 성장 상품 §1–4](../balance/endgame-offers.md)

- 이 커밋 · v3 경제 바이블과 재화 원장 갱신 · 84일 5프로필 × 8시드의 잔액 600행 일치, 첫 5·6티어와 마지막 앱 120개 관측 재현, 로컬 코어 테스트 202건 통과 · 화면 세션 요청 없음. [경제 바이블 §1–8](../bible/04-economy.md)

- 이 커밋 · 실제 방전 시 구매 목표 저장, 복귀 정산 뒤 구매·수령·이득 있는 강화·밀기 제안 · 짧은 복귀·재실행·구매·초기화·동기화까지 로컬 코어 201건 통과 · 화면 세션 요청 `batteryRecovery.goal`을 복귀 카드에 연결하고 `setBatteryGoal`을 호스트에서 전달. [개발 제안 §2-3](../design/development-proposals.md#2-3-충전하고-돌아오면-하던-목표부터-이어간다) · [JSON 계약](../balance/api-changes.md#방전-뒤-구매-목표-복귀)

- 이 커밋 · 기존 줄만 쓰는 두 수 연쇄 코어 구현 · 160시드에서 뽑은 41판 짝 대조 27→34, 제안 33판 모두 성공, 코어 196건 통과 · 화면 세션 요청 온보딩 이후 무폭발 두 번에 `state.chainSetup.firstId`만 한 번 강조. [개발 제안 §2-2](../design/development-proposals.md#2-2-한-번-밀어-다음-수를-만든다) · [JSON 계약](../balance/api-changes.md#두-수-연쇄-힌트)

- 이 커밋 · 같은 파일·GB 환생 상점 63분기와 한도 항목 분리 18분기 · 신규/상실은 파일 0/1, GB 1/1, 한도 제외 0/0 · 운영 채택 보류, 다음은 성공 구매 조합에서 한 항목만 대조, 화면 세션 요청 없음. [환생 상점 고정 예산 §1–5](../balance/late-prestige-shop-pilot.md)

- 이 커밋 · 동일 24판에서 국소 완충 복원과 동기화 직전 실수입 계승 72회 고정 재생 · 추가 벽 돌파 0건, 다음은 같은 파일·GB로 사는 환생 상점 조합 비교. [후반 계승 대조 §1–4](../balance/late-continuation-pilot.md)

- 이 커밋 · 후반 가격·단일 앱 수입 24판 × 4분기, 추가 레벨업 0건 · 승계 상점 배율 완충 15판(압축 중앙 5.21자리), 완충 없는 파일 0 판 9건 · 두 조건을 갈라 검증할 다음 후보를 기록. [가격·수입 분리 §1–5](../balance/late-price-income-isolation.md)

- 이 커밋 · 후반 강화 배분 41판에 지갑 절반/전액 대조, 기존 구매일 4개 일치 · 전액에서 강화 구매 0회 26판, 두 세션 시작 모두 최저 강화가 지갑을 초과한 판 24, 배분으로 추가 레벨업 0 · 가격과 강화 수입을 분리하는 후속 후보 기록. [후반 강화비 §1–5](../balance/late-upgrade-allocation.md)

- 이 커밋 · 후반 실수입 진단 6회, 기존 마지막 앱 시각 모두 일치 · 현행 돌파 42건 중 41건 보정 추가, 덱 한 칸 후보 실행 9건의 최대 충당률 0.001084% · 다음 후보는 벽 전 같은 예산의 강화 분배. [후반 수입 진단 §1–5](../balance/late-income-diagnostic.md)

- 이 커밋 · 개발 제안 6건을 누적 기록, 기존 환생 원자료에서 같은 회차 연기→초기화 289건 중 추가 레벨업 12건 재집계 · 다음 우선순위는 재도달 보정 이후 실수입 진단 · 화면 연결은 제안 검토 이후. [개발 제안 §1–3](../design/development-proposals.md)

- 이 커밋 · `5f69d21`의 초기화 연기 40회에서 역전 10→12/32, 격리 코어 재도달 +2 후보는 위험 4쌍 중 1쌍 회복으로 확대 보류 · 첫 5·6티어 각각 0/32, 코어 192건, 하이파이브 추가 후 SQL 가상 집계 21개 통과 · 화면 세션 기존 요청은 알림 선택·첫 방전 카드·전경 복귀 계측 3종 연결. [환생 대조 §1–5](../balance/late-reset-audit.md) · [첫 플레이 계측 §6](../balance/closed-test-metrics.md#6-미루-첫-플레이와-완충-복귀)

- 이 커밋 · 두 규칙 168일 80회 대조, 마지막 앱 역전 현행 10/32·곡선 완화 16/32로 후보 폐기 · 84일 원본 240값 일치, 첫 5·6티어 각각 0/32 · 화면 세션 요청 없음. [168일 보고 §1–5](../balance/paid-last-app-168.md)

- `4b891fb` · 미루 알림의 발송 경합·세이브 경합 보완, 첫 플레이·권한·복귀 계측 SQL · 코어 192건·SQL 가상 집계 19개·Android 호스트 대역 컴파일 통과, 전체 앱 컴파일은 Kakao 저장소 HTTP 403 · 화면 세션 요청 선택·첫 방전 카드·전경 복귀 계측 3종 연결 및 실기기 확인. [계측 §6](../balance/closed-test-metrics.md#6-미루-첫-플레이와-완충-복귀) · [실기기 재현 §1–2](../qa/miru-reminder-device-check.md)

- 이 커밋 · 미루 v5 대사·온보딩, 이름/저장 이관, 완충·선물·복귀 알림, 상황 반응, 신규 SD 발주 목록 · 코어 190건·브라우저 2종·Android 리소스 통과 · 화면 세션 요청 360px 한·영과 실제 Android 권한·배경 발송 확인. [수정 보고 §1–4](../qa/miru-dialogue-v5-report.md) · [그림 발주 §1–2](../design/mascot/miru-scene-asset-requests.md)

- 이 커밋 · 외부 작가용 미루 브리프를 게임·역할·장면·납품 형식까지 독립 문서로 다시 작성 · 입력은 브리프와 대사 CSV 두 파일 · 화면 세션 요청 없음. [작가 브리프](../design/mascot/miru-dialogue-rewrite-prompt.md)

- 이 커밋 · 미루 전수 대사 검토표와 작가용 수정 요청 · 화면 원문 102키, 개정안 19장, 푸시 초안 3상황 · 화면 세션 요청 완충은 첫 온보딩에서 드는 예이고 선물·복귀도 게임 알림으로 다루며, 대사 적용은 작가 검토 이후. [CSV](../design/mascot/miru-dialogue-review.csv) · [수정 요청](../design/mascot/miru-dialogue-rewrite-prompt.md)

- 이 커밋 · 미루 폰 속 알람과 첫 폭발 중심으로 첫 플레이 개정, 허용 시 환호·거절 시 짧게 아쉬워하는 분기 · 한영 대사·장면 순서·그림 ID 정적 검증 · 화면 세션 요청 첫 밀기 전 도크 순회 제외, 신규 온보딩 명찰 미루/Miru, 권한 선택·첫 완충 알림 연결. [정본 데이터](../design/mascot/onboarding-first-play.json) · [인계 §1–5](../design/mascot/onboarding-first-play.md)

- 화면 세션 요청 · 첫 배터리 소진 안내와 사용자가 선택한 완충 알림 1회, 이어지는 온보딩 18장 및 배터리 대사 3장 · 코어 185건 통과, 실제 충전 간격과 완충 시각을 기존 배터리 규칙에서 계산 · 첫 소진 저장 확정과 Android 알림 권한·로컬 예약을 화면 호스트에서 연결. [흐름·대사·검수 §1–3](../design/mascot/battery-return-onboarding.md)

- 화면 세션 요청 · 전신 명찰 제보 APK의 번들 확인, 전신·온보딩 대화 상자와 본문 세로 중앙 통일, 미르 대사 감사 18장 반영 검토 · 정본과 앱 번들의 현재 이름값 일치, 한·영 제한 전수 검사. [감사 §1–3](../qa/miru-dialogue-audit.md)

- 이 커밋 · 84일 5프로필×8시드 페이싱 · 월간 5/8·터보 4/8, 무과금 5티어 5.51일·첫날 29건, 첫 5·6티어 각각 0/32·코어 182건 통과 · 화면 세션 요청 Lv94 성장 미션과 앱 P 견적을 기존 필드로 표시. 마지막 앱 역전·동률 5/21, 미판정 11은 출시 검수에 남김. [수치와 재현](../balance/paid-pacing-recovery.md#1-기준과-판정)

- `11a7999` · 쾌감 진단 · Best 15/15·Novice 8/8에서 30초 내 물리 2폭발, 첫날 10분 이후 대기 87.1% · 화면 세션 요청 실제 조작 가능 시간과 배터리 대기 분리 검증.

- `0b7a463` · 본편 조작감 값 · 코어 181건 통과, 첫 폭발 예약 300→140㎳ 제안 · 화면 세션 요청 snapshot().feelParams와 200㎳ P95 목표 연결.

- `0b7a463` · 복귀·일일·출석·초기화·주간 루프 제안 · Novice 첫 배터리 대기 중앙 303초를 근거로 복귀 시점 우선 · 화면 세션 요청 현재 시트에 다음 행동·다음 보상·재도달비를 연결할 위치 검토.

- `f7589fe` · 배포 승인 대기 절차와 복원 · Functions 모의 테스트 20건 통과 · 화면 세션 요청 호스트 연결 커밋만 공유, 승인 뒤 별도 배포.

- `b3393a1` · 비공개 테스트 페이싱과 5프로필 8시드 84일 대조 · 코어 180건·84일 120회 완료, 무과금 5티어 7.17일과 첫날 해금 29건 · 화면 세션 요청 기존 레벨업 키 사용, API 해금 레벨 4종 확인.

- `df5ffb7` · 원격 설정 범위 검사·버전 롤백과 계측 20종 스키마 · 코어 180건·운영 도구 3건 통과 · 화면 세션 요청 applyTuning 성공본만 캐시에 저장.

- `c6fb595` · 세이브 0·1·2 이관, 손상 복구, 클라우드 동시 저장 보호, 순위 검증 중복 호출 제한 · 코어 180건·서버 20건 통과 · 화면 세션 요청 저장 복구·충돌 계약 연결, 결제 영수증 확인 흐름 유지.

- `ad0743c` · L1 발급·재전송 방지·코어 재생 검증과 비공개 격리 · Python 16건·코어 173건 통과 · 화면 세션 요청 도전 전 beginWeeklyL1, 종료 후 rankMoves 제출.

- `b99ce60` · Play 구매 검증·승인 및 회수 원장 · Python 13건 통과 · 화면 세션 요청 결제 전 계정 키, 지급 전 검증, 저장 후 소비, 복원 시 서버 구독 확인.

- `59546ec` · 화면 `82b672f` 병합, 타이틀 v3+·정본 FX·불빛 광장·힌트별 로딩 SD·P 강조·Android 온보딩 스모크 이식 · `python3 tools/game-page/build.py` 통과, FX 원본과 번들 바이트 일치. 로컬 시안의 Chromium 렌더링은 조직 정책 차단으로 소스에서 옮겼음 · 화면 세션은 [인계 §4](../design/handoff-title-fx-loading.md#4-게임-검수-주소와-분기)의 주소로 세 해상도, 360px 한·영, paneltest와 Android 스모크를 검수.

- `da9f2ab` · 화면 `4ca6821`까지 병합, 강조 SD·알림창 끌기·레벨업 카드·보상 안내·영문 단수·가격 예외, 낮 잠금 화면과 꾸미기 8종 미리보기 · `python3 tools/game-page/build.py` 통과, `paneltest.js` 원본 유지 · 현재 요청대로 옛 키아트를 제거하고 잠금 화면 v3 사용. 화면 브랜치의 키아트 유지 메모와 다른 점은 검수 문서 §3에 남김. `?notitle&novn&onb=next&lang=en`, `__titleV3` 및 360px 한·영은 화면 세션 검수. [검수 위치 §2](../qa/title-v3-review-fixes.md#2-검수-위치)

- `8b03fb5` · 화면 `68143b8` 병합, 미르 온보딩 v3·재실행·60초 후속 안내, 버튼 한 줄 정렬과 시즌 f51 연결 · `python3 tools/game-page/build.py` 통과 · 화면 세션은 `?onb=swipe`, `?onb=progress`와 `__onb()`, `onbtest.js`로 검수. 360px 한·영 버튼은 [검수 범위와 전후 문구](../design/button-copy-360.md) 참고. Android 첫 터치 스모크는 구 FT 선택자를 사용 중이므로 다음 기기 검증에서 `__onb()`로 전환 필요. [온보딩 검수 §6](../design/mascot/onboarding-v3.md#6-화면-구현과-검수-위치)

- `0d52ad8` · 화면 `d05c525`의 장면 분기·기기 큐 정리·구매 감사 A를 병합 · 생성 HTML이 병합된 원본 빌드와 바이트 일치 · 화면 v3 연결 때 `VN_FULL`의 구버전 폴백과 기존 `vnQ`에서도 `tutorial_done`을 빼 주세요. `sdTry`에서 `|`를 공백으로 합치면 구매 감사의 변형이 이어서 나오므로 한 변형만 골라 주세요. [온보딩 §2](../design/mascot/onboarding-v3.md#2-기존-키와-첫-조작-계약)

- `50801fa` · 미르/Miru 이름, 온보딩 대사 18키와 첫 밀기·후속 안내 재생, SD 그림 5종 교체 · 코어 171/171, 안내 행은 64시드 전부 폭발, 40판 모두 첫 레벨업·해금 즉시/다음 4.5초, 후속 표시 60초, 첫 10분 일반 전신 2장·대기 0, 게임 페이지 생성 검사 통과 · 화면은 `hint().id` 행을 한 번 밀게 하고 기존 `levelUp`을 모아 후속 안내 한 장으로 보여 주세요. `alli_tutorial_done` → `tier:merged`, `mergeInto:ftue:handoff`. 구매 감사 `d12`, 초기화 설명 `f52`·SD `g05`, 시즌 시작 `f51` 제안. [온보딩 §1~4](../design/mascot/onboarding-v3.md) · [API](../balance/api-changes.md#미르-온보딩-v3) · [꾸미기 발주 §5](../balance/season-cosmetics-catalog-draft.md#5-썸네일과-미리-보기-발주)

- `c7cee08` · 화면 `c3071f9` 기준 검증 및 그림 후속 `81ecdaf` 병합, 전신 대사 47개 분류(전신 11·SD 16·합침 20), 겨울·해빙 꾸미기 초안 8종, 한·영 14일 테스터 안내 · 코어 169/169, v2 16/16·역전과 동률 0/32 및 원자료 일치, 5프로필 × 8시드에서 첫 1시간 전신 3장·10분 대기열 0장 · 화면은 `alliScenes[].tier`로 분기하고 SD는 `art`, 합침은 `mergeInto`를 써 주세요. 기기에 이미 저장된 `vnQ`에도 전신 키만 남겨 주세요. 후속 그림 `f52`는 초기화 시트의 첫 설명 컷에 활용할 수 있습니다. `alli_unlock_reset`의 배달 등급은 SD입니다. [분류·재생 §4~5](../balance/miru-scene-triggers.md#4-표시-분류) · [응답 예시](../balance/api-changes.md#알리-대화-표시-등급) · [꾸미기 §2~3](../balance/season-cosmetics-catalog-draft.md#2-카탈로그) · [테스터 안내](../content/play/closed-test-tester-guide.md)

- `778fe0b` · 화면 `6be9650` 병합, 실제 초반 대기열 재생·꾸미기 두 자리·비공개 KPI SQL·데이터 보안 점검 · 기존 167건과 신규 1건 통과, v2 16/16·역전/동률 0/32, 가짜 Firebase KPI 10/10. 40판 첫 10분 대화 3장, 10분 대기열은 연속 23.05~26.06 조작 가능 분에 소진. 레벨업 대기 중앙 30.85초/최대 60.20초(가이드 포함) · 화면은 `cosmeticLoadout.title_bg`·`alli_outfit`의 `null`을 기본으로 사용. `lvBig`에서 첫 10분 Lv5·10·15만 명시하면 Lv20도 뜨는 경우를 막을 수 있고, 재실행을 가로지르는 공유 간격은 별도 저장이 필요합니다. [대기열 검증 §2–3](../balance/closed-test-paced-presentation.md) · [슬롯 JSON](../balance/cosmetic-expansion-slots.md#1-장착과-화면-계약) · [KPI SQL](../balance/closed-test-queries.sql) · [데이터 보안](../content/play/closed-test-data-safety-review.md)

- `215e043` · 화면 `7cf6de0` 병합, 초반 알리 자격·오프닝 `offerN`·옵션 `info().cohort` · 기존 165건 유지, 신규 포함 167/167, v2 16/16·역전/동률 0/32 및 CSV 일치. 시드 5 초기 신호 JSON 확인, 40판 첫 10분 대화 후보 16~19건·레벨업 9~13건 · 화면은 보상 계측에 `claimables[].offerN`/`claimed[].offerN`을 써 주세요. 대화 최대 3장/60초, 레벨업 Lv5·10·15 제안은 별도 표시 정책으로 검토할 수 있습니다. [빈도 검증 §1~4](../balance/closed-test-opening-presentation.md) · [필드와 예시](../balance/closed-test-metrics.md#오프닝-보상과-빌드-이름)

- `4fb5f1d` · 비공개 테스트 이벤트 20종, 레벨업 해금 167개, 알리 본편 장면 47개와 반복 동기화 보정 · 코어 165/165, v2 16/16·역전/동률 0/32 및 원자료 일치, 광고 시드 2의 간격 8.17 → 7.00일(90일 동일 시드 5프로필 × 8) · 화면은 계측·해금 locale·`alliScenes` 큐를 연결하고 호스트는 신호 응답을 전달하기 전에 세이브를 기록해 주세요. 특히 달력·구매 감사가 오는 `snapshot`에서 필요합니다. [계측표](../balance/closed-test-metrics.md) · [API 계약](../balance/api-changes.md#비공개-테스트-계측--레벨업--알리-장면) · [장면 신호 §1](../balance/miru-scene-triggers.md#1-화면-계약과-저장) · [동기화 검증](../balance/closed-test-sync-bottleneck.md)

- `bfa4ef0` · 모음함·모두 받기·다음 행동 견적·강화 차이·복귀 요약과 첫 10분 보상 · 코어 156/156, v2 16/16·과금 역전과 동률 0/32, v3 초기화 첫 40건 동일. 60시드 최장 공백 50초 · 화면은 모음함 배지에 `bulkEligible`, 추천 묶음에 `n`, 안내 중 신규 보상에는 `openingRewardNextAt`의 1회 갱신을 연결해 주세요. [검증 보고](../balance/ux-overhaul-core-v3.md) · [API 예시](../balance/api-changes.md#ux-대개편의-코어-계약)

- `0c19d80` · 게임 앱 8종·도전 전용 판·전화 받기 −10%p·첫 판 보정과 표시 신호 적용 · 코어 152/152, v2 16/16·역전과 동률 0/32, v3 유지. 점등 5~15분 전 중앙 15/15구간, 서툰 첫 판 P90 98.4분, 수입원 충격 −0.64/−0.86자리. 광고 한 시드 반복 동기화 중앙 8.17일 · 화면은 `answerCall{id}` 응답 `state`, `challenge.batteryUnlimited`와 `deck`, 게임 앱의 `resetsRemaining`을 연결해 주세요. [검증 보고](../balance/progression-v3-followup.md) · [화면 계약](../balance/api-changes.md#v3-첫-판과-게임-앱)

- `1b99171` · 회차별 성장 둔화와 주간 동기화를 검증해 기본 게임에 v3 활성화 · 대표 10판 초반 70~84분, 후반 126~129분, 첫 동기화 21~25일, 반복 개인 중앙 6.75~7일. v2 16/16·역전과 동률 0/32, 코어 148/148. 운영 수입원 방어의 짝 비교 −0.54/+0.23자리 · 화면은 `snapshot().prestigeRhythm.resetSuggested`가 참일 때 초기화 타일과 메뉴에 빨간 점을 표시해 주세요. [검증 보고 §3~6](../balance/progression-v3-cadence.md) · [API 예시](../balance/api-changes.md#환생-리듬과-동기화-잠금)

- 이 커밋 · 화면 브랜치 `9cfec18`까지 병합하고 성장률 기반 초기화 후보, 동기화 최소 3회 잠금, 벽 신호를 코어에 추가 · 코어 147/147, 기본 v2 화면 기준 16/16·과금 역전과 동률 0/32. v3 초기화 활동 중앙 72.22~73.80분, 큰 벽 통과 113/113. 수입 10배 충격 미달로 v3 비활성 · 화면은 `panel().syncMinResets`와 `snapshot().prestigeRhythm` 계약을 참고해 주세요. [검증 보고 §1~5](../balance/progression-v3-rhythm.md) · [API 예시](../balance/api-changes.md#환생-리듬과-동기화-잠금)

- 이 커밋 · 같은 `34e2e52` APK에서 실제 Android WebView 프레임을 계측 · API 30 화면 간격 p95 기본 2,400.01ms(4표본·유리 금 미확인), 0.75배 1,649.99ms, 동작 줄이기 933.36ms. 동작 줄이기 큰 효과 0회, 저해상도에서는 큰 효과 유지. 라이트·다크 15분 터치 통과, 통합 구매 스모크는 덱 장착 단계 미통과 · 화면은 기본 폭발의 Canvas 그리기 부하와 저해상도의 큰 효과를 줄여 주세요. [계측·검증 보고](../balance/progression-v3-iteration2.md#3-android-테스트-apk와-프레임) · [테스트 APK](https://github.com/graviton94/donotdisturb/actions/runs/46885887798/artifacts/15608200193)

- 이 커밋 · v3 동기화·상점 밸브·Lv100 보상·앱 계단·500단계 이후 일괄 견적 검증 · 코어 145건, 기본 v2 16/16·0/32 원자료 일치. Lv100 후보 84일 내 8/8, 충격 +2.255/+1.863/−0.886으로 v3 비활성 · 화면에는 `categorySynergyPct` 추가. 원래 Android APK `34e2e52`의 라이트·다크 첫 강화·5연타 통과. 프레임은 같은 APK 재사용 검사로 확인 중. [v3 2차 검증](../balance/progression-v3-iteration2.md)

- 이 커밋 · APK 재검사에 통과한 터치 검사와 같은 API 30·화면 깨우기·잠금 해제 적용 · 앞선 재검사는 에뮬레이터 창 포커스 부족으로 프레임 미측정 · 새 APK는 만들지 않습니다.

- 이 커밋 · 기존 APK 재검사 초기화 경로 수정 · 이전 재검사는 새 설치에서 `files` 디렉터리가 없어 계측 전에 끝났다. 디렉터리를 만들고 프레임 수치를 CI 주석에도 남긴다 · 화면 쪽은 같은 APK를 계속 사용합니다.

- 이 커밋 · 통합 CI에서 쇼핑 뒤 덱 시트를 기다리다가 실패해 VFX까지 진행하지 못함 · APK `34e2e52`만 재사용하는 에뮬레이터 VFX 검사를 추가, Node·Python 문법 검사 통과 · 화면 쪽은 기존 덱 진입 실패를 확인해 주세요. [기존 Android 실행](https://github.com/graviton94/donotdisturb/actions/runs/46885887798)

- 이 커밋 · v3 반복 동기화가 밀기 사이 충전 시간을 세도록 변경 · 5프로필 60일에서 중앙 45분, 311/311쌍 30~60분. 첫 동기화 Lv75 유지 · 후보 UI는 `panel().prestige.syncEntryLevel`과 `canSync`를 사용합니다.

- 이 커밋 · 화면 VFX 3748d02 병합, Android WebView 연쇄 9 계측 추가, 미사용 pixelfx 웹 사본과 빌드 스크립트 정리 · Node 문법과 현재 Android 소스 참조 확인, 통합 CI 1회 예약 · 화면 쪽은 `game.tpl.html`의 옛 pixelfx 주석을 정리해 주세요. 보관용 네이티브 그림의 고지는 `app/legacy/pixelfx/NOTICE.txt`에 있습니다.

- 이 커밋 · 성장 v3 하니스와 단계표, 피버·방해·에너지·환생 후보, 시즌 1 세 품목 공개와 피버 칭호 정리 · 코어 140건 통과, v3 7/16·불변식 2/6로 v2 기본값 유지, 40판 16/16·역전/동률 0/32 원자료 일치 · 화면은 `cosmeticReveal`과 카드 `revealed`를 읽고 `notification_tsunami`, `overload_wave_up_to_9`, `assist_Overload`·`assist_Overload_d`를 피버 문구로 바꿔 주세요. 타격감 실이식이 올라오면 통합 Android CI 1회. [v3 보고](../balance/progression-v3-report.md) · [API](../balance/api-changes.md#v3-성장-후보와-시즌-1-공개)

- 이 커밋 · Lv75 진입과 동기화 이후 파일 곡선을 조정 · 코어 135건 통과, 화면 기준 16/16, 단계 역전·동률 0/32, 광고 55.50일·1.311배. 부스트와 오버클럭을 한 접속에 사용한 광고 8판만 다시 실행 · 복귀 광고 버튼에 `adOfferAvailable`을 연결한 뒤 통합 Android CI와 APK를 한 번 진행합니다. 피버 문구 키는 다음 줄에 있습니다. [검증 보고서](../balance/LAUNCH-V2-REPORT.md)

- 이 커밋 · 복귀 광고 +70%를 그 정산에만 지급하고 첫 회차 60회 무료 밀기를 앱·시뮬 공용 코어로 옮김 · 코어 135건, 브라우저에서 덱 순서와 299,999/300,000ms 경계 확인. 84일은 11/16, 역전 1/32 · 화면 요청은 복귀 버튼에 `adOfferAvailable` 연결과 `overload_wave_up_to_9`(피버 중 밀기 9회), `assist_Overload`·`assist_Overload_d`(피버 충전) 문구 반영입니다. [API 계약](../balance/api-changes.md#복귀-광고는-현재-정산에-한-번)

- 이 커밋 · v2 운영 기본값과 대조군 84일 원자료·재현 명령 정리 · 코어 133개, 피버 90/90, 화면 기준 14/16, 과금 역전·동률 0/32, 광고 1.260배. 오프라인 52.90%와 해금 공백 9.41/20.00일 미달. BridgeSlow 계측·스모크는 추가했고 Android 실행과 APK는 보류 · 화면 세션은 `renderDeck`의 `state.deckApps` 순서와 `deckPreview`, 백업 `Fever` 표시를 연결해 주세요. [검증 보고서](../balance/LAUNCH-V2-REPORT.md) · [화면 계약](../balance/api-changes.md)

- 이 커밋 · 중반 수동 수입을 보강하고 인증번호에 이전 지급액 배율이 겹치지 않게 정리 · 84일 40판 14/16, 과금 단계 0/32, 광고 가속 1.260배. 오프라인 52.90%와 Lv74 해금 공백이 남음 · 화면 세션 요청은 앞줄의 덱 슬롯 순서와 미리 보기 연결.

- 이 커밋 · 자동 정리 제거·백업/GB 환급, 자연 충전 30칸·60초, 보조배터리 +15 누적, 덱 파워·미리 보기, BridgeSlow 계측 적용 · 피버 패턴별 30/30, 코어 테스트 133건 통과, 84일 기본값 판정 진행 중 · 화면 세션은 `renderDeck`에서 `state.deckApps` 순서를 사용하고 `deckPreview`를 연결해 주세요. Chromium에서 코어 역순 저장과 화면 카탈로그 순서의 불일치를 확인했습니다.

- 이 커밋 · **공동 영역 예고:** 화면 계약 12/2 추가분에 맞춰 Android와 개발 서버에 읽기 전용 `deckPreview`를 연결한다 · 화면 `3441f52` 병합 · `apps` 배열과 기존 쉼표 문자열을 모두 받는다.

- 이 커밋 · 게이지 100에서 발동하는 10초 피버 API와 시작·종료 비트 적용 · 화면 API 테스트 15건 통과 · 화면 세션은 에너지가 0이어도 `fever.activeMs > 0`이면 밀기를 허용하고 백업 항목 `Fever`를 표시해 주세요.

- 이 커밋 · 앱 구매 즉시 장착, 수입 순위, 덱 순서 저장 적용 · 코어 테스트 132건 통과 · 화면 세션은 `state.deckApps` 순서로 슬롯을 그려 주세요.

- 이 커밋 · **공동 영역 예고:** Android와 개발 서버의 `buy`에 `equip` 전달, `fever` 호출, 스냅샷의 피버 종료 비트를 연결한다. 이후 BridgeSlow에 저장·잠금·응답 계산 시간을 기록한다 · 화면 브랜치 `64617a6`의 계약과 현재 호출 확인 · 화면 세션은 덱 슬롯을 `state.deckApps` 순으로 그려 주세요.

- 이 커밋 · 실기기 피드백 테스트 APK `dae7709` 검수 완료, 라이트 재검사 파일 정리 · Android 12 스플래시 신호·거래/복원·5분 이상 복귀 정산 통과. 라이트·다크 새 설치 15분에서 65초 복귀 카드 없음, 상태바 높이 전달, 첫 강화 +1과 같은 앱 5연타 +5 통과 · 화면 세션은 앞서 적은 충전·보조배터리 필드를 사용해 주세요. [테스트 APK](https://github.com/graviton94/donotdisturb/actions/runs/46537100248/artifacts/15435272683) · [Android 12·다크](https://github.com/graviton94/donotdisturb/actions/runs/46537100248) · [동일 APK 라이트 재검증](https://github.com/graviton94/donotdisturb/actions/runs/46540745305)

- 이 커밋 · 라이트 획득 카드 유지 시간을 DOM에서 바로 재고 동일 APK로 라이트만 재검사 · Android 12 스플래시·5분 복귀·거래/복원 및 다크 15분 통과. 처음 라이트는 구매 직후 발생한 클릭이 획득 카드에 도착해 차단됐지만 검사기가 카드 표시 시간 안에 읽지 못함 · 화면 세션 새 요청 없음. [기존 CI](https://github.com/graviton94/donotdisturb/actions/runs/46537100248)

- 이 커밋 · WebView 로딩 준비 신호로 Android 12 스플래시 넘김, 읽기 전용 진단 CI 정리 · 코어 131건 통과, 에너지 84일 40개 시나리오 16/16과 역전·동률 0/32, Android 12 재검사 · 화면 세션 요청: `review19test.js`의 결과 확인 뒤 도전 시트 복귀 대기를 반영해 주세요. [첫 Android 12 실패 로그](https://github.com/graviton94/donotdisturb/actions/runs/46536451628)

- 이 커밋 · **공동 영역 예고:** 로딩 화면 준비 뒤 `window.Game.ready()`를 한 번 알리는 호출을 추가한다 · Android 12에서 WebView 프레임 대기 신호가 오지 않았음 확인 · 화면 로딩 UI는 그대로 두고 준비 신호만 추가

- 이 커밋 · 이미 끝난 Android 12 실행의 서명 로그 다운로드 요청 수정 · 사진 확보, 로그 리디렉션 인증 오류만 재조회 · 화면 세션 새 요청 없음

- 이 커밋 · Android 12 스모크 중단 기록 읽기 · APK 빌드 통과, 스모크 원인 확인 중 · 화면 세션 새 요청 없음

- 이 커밋 · 화면 `9c45e93`의 실기기 피드백과 Android 스플래시·안전 영역·5분 복귀·Play 환불 확인·배터리 변경 통합 · 코어 131건 통과. APK와 화면 기준 40개 시뮬 확인 중 · 화면 세션은 `snapshot().chargeEveryMs`와 `powerBankReserve`로 배터리를 표시해 주세요. 정산·패스 필드 원본 [api-changes.md](../balance/api-changes.md#실기기-피드백--시스템-바-복귀-play-패스)

- 이 커밋 · **공동 영역 예고:** Play 패스 상태가 바뀌면 열려 있는 시트와 상단 칩을 다시 읽도록 `game.tpl.html`에 `window.onPassChanged()` 브리지 콜백만 추가할 예정 · 화면 브랜치 `9c45e93` 병합 확인, 화면 디자인은 화면 세션 작업을 따름 · 동일 콜백 이름을 쓰는 작업이 있으면 알려 주세요.

- 이 커밋 · 화면 `e30bc64`를 합친 `6ee1fb4` 테스트 APK 검증, 다크 재검사 workflow 제거 · 라이트·다크 각각 첫 강화 같은 앱 +1/완료 1회, 같은 자리 다섯 탭 같은 앱만 +5/완료 5회, 강화 연출 오류·누락·중복 0건, 빌드와 거래·복원 스모크 통과 · 화면 세션은 부분 키프레임 수정의 Android 확인 완료, 실기기 제보가 오면 확인. [테스트 APK](https://github.com/graviton94/donotdisturb/actions/runs/46449354279/artifacts/15392549668) · [라이트 결과](https://github.com/graviton94/donotdisturb/actions/runs/46449354279/artifacts/15394922590) · [다크 재검증](https://github.com/graviton94/donotdisturb/actions/runs/46451214752)

- 이 커밋 · 다크 재검사 체크아웃에 APK의 전체 커밋 SHA 사용 · 첫 재검사는 Git 체크아웃에서 멈춰 앱 검사를 시작하지 못함 · 화면 세션 요청 없음

- 이 커밋 · 6ee1fb4 다크 새 설치 검사만 같은 APK로 재실행 · 첫 다크 검사에서 한 번 재시도 후에도 창 포커스 없음으로 미완료(인프라), APK 빌드 통과 · 화면 세션 요청 없음

- 이 커밋 · 화면 브랜치 `e30bc64` 병합, 첫 강화 +1과 완료 1회, 같은 좌표 5회에서 같은 앱만 +5와 완료 5회, 강화 연출 오류 0건으로 Android 판정 보강 · 라이트·다크 CI 예정 · 화면 세션에는 CI 결과를 이 문서에 이어서 공유

- 이 커밋 · 05cad55/46439519295 강화 연타 원인 인계 및 임시 분석 CI 제거 · 빌드·거래/복원 스모크 통과, 라이트·다크 모두 첫 강화만 +1 후 `upgradeN error: Failed to execute 'animate' on 'Element': Partial keyframes are not supported.`로 중단 · **화면 세션 요청:** `tools/game-page/game.tpl.html`의 `pulseUpgrade()`에서 첫·끝 키프레임에도 `transform: 'scale(1)'`을 넣어 구형 WebView에서 같은 속성 집합을 쓰고, 두 테마의 첫 강화에서 `fresh-act upgradeN done`이 찍히는지 확인해 주세요. 고친 커밋을 `screen.md`에 올리면 주도 세션이 같은 좌표 Android 5탭을 재검증합니다. [Android CI](https://github.com/graviton94/donotdisturb/actions/runs/46439519295) · [실패 발췌](https://github.com/graviton94/donotdisturb/actions/runs/46443719059)

- 이 커밋 · 05cad55 Android 연타 실패 원본만 읽는 임시 CI · 빌드·거래 스모크 통과, 라이트·다크 추가 연타 검증 실패 · 원본 확인 중, 화면 수정 요청은 결과에 기록

- 이 커밋 · 창 포커스 1회 재시도와 인프라 분리, 같은 자리 강화 ×1 다섯 번 검사, 12/2 배포 절차 · 로컬 포커스 네 경로·Functions 2건·L1 날짜 세 경계·스크립트 문법 통과, Android 라이트·다크 CI 예정 · 화면 세션은 7276f02 반영 완료, 새 요청 없음

## 다음 목표: Play 비공개 테스트 시작

12월 2일 서버 배포와 12월 14일 L1 전환 준비를 멈춘다. 프로덕션 신청 단계에서 날짜를 다시 정한다. 순서는 최신 APK 실기기 10분 → 문제 수정 → 비공개 테스트 → 14일 피드백 반영 → 프로덕션 신청이다. 현재 코드에는 기존 L1 날짜가 남아 있으므로 비공개 테스트가 그 날짜를 넘기면 AAB 제작 때 로그인과 주간 순위 제출을 다시 확인한다.

1. **AAB 받기.** 사용자가 제작을 승인하면 GitHub Actions → **Android AAB (Play)** → **Run workflow**에서 검증한 브랜치와 제출 버전을 고르고 `track=none`으로 실행한다. Gradle은 기존 Play 업로드 키로 서명한 `app/build/outputs/bundle/release/app-release.aab`를 만든다. 실행이 끝나면 **Artifacts → DoNotDisturb-aab**에서 ZIP을 내려받아 `out/DoNotDisturb-<버전>-<실행번호>.aab`를 꺼낸다. 패키지 ID는 `io.github.graviton94.donotdisturb`다. [AAB 워크플로](../../.github/workflows/android-aab.yml)
2. **비공개 트랙에 올리기.** 사용자가 Play Console에서 앱을 선택하고 **테스트 및 출시 → 테스트 → 비공개 테스트 → 트랙 관리**로 간다. 배포할 국가·지역을 고른 뒤 **새 버전 만들기**에서 AAB와 출시 노트를 넣는다. Play가 요구하는 앱 콘텐츠, 데이터 보안, 스토어 등록정보 미완료 항목을 확인하고 검사 오류를 해결한 뒤 검토에 보낸다. 앱 서명 설정을 마친 뒤 **앱 무결성**에서 Play의 앱 서명 인증서 지문을 확인한다. Play 설치본의 Google 로그인에 필요한 SHA-1·SHA-256을 Firebase에, 카카오 키 해시를 카카오 콘솔에 등록하거나 기존 등록과 대조한다. [콘솔 항목과 답안](../content/play/play-console.md)
3. **테스터 초대.** 트랙의 **테스터** 탭에서 Google 계정 이메일 목록을 만들거나 Google 그룹을 지정한다. 피드백을 받을 주소나 URL을 등록하고 변경사항을 저장한다. 비공개 버전이 테스터에게 열리면 콘솔의 참여 링크를 보낸다. 테스터는 등록한 계정으로 링크를 열어 테스트에 참여하고 Play에서 설치한다. 내부 테스트에 이미 참여 중인 사람은 비공개 트랙 참여가 막히면 내부 테스트에서 먼저 나간다. 사이드로드 APK와 Play 서명이 달라 설치가 막힐 때는 기기의 진행 상태를 먼저 확인한 뒤 기존 APK를 제거한다. 테스터 연락처는 Play Console 또는 Google 그룹에서 관리한다. 결제까지 확인할 계정은 Play Console의 라이선스 테스트 목록에도 별도로 추가한다. [Google Play 테스트 트랙 안내](https://support.google.com/googleplay/android-developer/answer/9845334?hl=ko)
4. **14일 집계.** 초대를 보낸 수와 실제 참여한 수를 구분한다. **최소 12명이 14일 연속으로 참여한 상태**를 유지하고 Play Console 대시보드가 프로덕션 신청 가능으로 바뀌는지 확인한다. 참여 링크와 함께 첫 구매·첫 강화·같은 자리 5연타·모두 강화·복귀 보상에서 어려웠던 점을 알려 달라고 안내한다. [Google Play 비공개 테스트 요건](https://support.google.com/googleplay/android-developer/answer/14151465?hl=ko)

## 실기기 피드백 반영

- Android 12 이상은 앱 아이콘이 있는 시스템 스플래시를 웹에서 로딩 화면을 준비했다고 알릴 때까지 유지한다. Android 11 이하 시작 창에도 같은 배경과 아이콘을 쓴다. 몰입 모드에서 잠깐 보이는 바는 판을 움직이지 않고, 알림창에는 숨겨진 상태바의 실제 높이도 넘긴다.
- 복귀 정산은 5분부터 받는다. `tuning_json`의 `offlineMinimumMinutes`로 5~15분 안에서 바꿀 수 있다. 짧은 부재는 이월하지 않는다. 짧게 자리를 비우는 일을 반복해서 복귀 보너스를 받는 경로가 생기지 않고, 기존 4회 플레이 시뮬의 세션 사이에는 몇 시간씩 비므로 그 일정의 정산량은 같은 조건이다.
- 앱 시작과 복귀마다 Play가 현재 보유한 구독을 확인한다. 성공한 조회에서 패스가 빠지면 광고 면제·배속·추가 파일·미사용 패스 오버클럭을 끊는다. 이미 지급한 데이터와 별도로 받은 오버클럭은 보존한다. 조회에 실패하면 재시도할 때까지 기존 정보를 사용한다. Play 클라이언트에는 정확한 만료일이 없어 화면에는 추정 시각을 보낸다. 정확한 만료일과 서버 환불 기록 대조는 Play 서버 연결 뒤 확인한다.
- 에너지 기본은 12칸과 3초다. 가속 중 3칸 이하로 내려가면 가장 빠른 충전 간격이 1초에서 1.7초로 늘어난다. 백업 상점 배터리 한 단계는 최대치 +2칸, 기본 충전 −0.2초, 저잔량 가속 한계 −0.1초를 준다. 보조배터리는 최대치까지 채우고 초과 6칸을 한 칸씩 쓸 수 있게 저장한다. 일일 도전은 기존 배터리 규칙을 사용한다.

### 에너지 84일 검증

화면에서 가능한 행동만 사용해 프로필 5종 × 시드 8개를 84일씩 돌렸다. 기준 `9c45e93`과 변경 뒤의 진행·연쇄·해금 CSV가 바이트 단위로 같았다. 두쪽 모두 16/16이며 인접 과금 역전·동률은 0/32다. 충전을 모든 상황에서 늦춘 대조군의 3.4초/1.4초 조합은 10/16, 3초/1.3초 조합은 14/16이었다. 두 대조군의 인접 단계 역전은 각각 0/32였다. [동일한 판정 원본](../balance/launch-v19-data/release/verdict.md) · [진행 원자료](../balance/launch-v19-data/release/seeds.csv)

```bash
./gradlew -p tools/economy-sim installDist
SIM_SCREEN_ONLY=1 tools/economy-sim/build/install/economy-sim/bin/economy-sim launch-v1 /tmp/dnd-device-energy 84 8 all Best
python3 tools/economy-sim/launch-v1-summary.py /tmp/dnd-device-energy/seeds.csv --release
```

Android 12의 5분 이상 복귀 검사는 에뮬레이터에 저장한 부재 시작 시각을 305초 앞당긴 뒤 실제로 앱을 다시 켰다. 두 15분 검사는 각각 65초간 실제로 다른 화면에 있었다. 라이트에서는 획득 카드가 최소 400ms 표시되는지 페이지에서 기록했다. 코어 테스트 131건과 화면 회귀 확인을 마쳤다. 이전 브라우저 회귀 원본은 새 일일 도전 복귀가 끝나기 전에 강화 시트를 확인하므로, 로컬 사본에서 도전 시트 복귀를 기다려 검사했다.

사용자 실기기와 Play 라이선스 테스터의 기존 환불 주문으로 최종 확인한다. 이번 APK 검사는 코어에 Play 활성 목록이 비었다는 결과를 전달해 배속·혜택 해제와 영수증 재전송을 확인한 범위다. Play 서버 영수증 대조와 실제 환불 거래는 수행하지 않았다.

## 결제·순위 배포 승인 대기

1. 앱 호스트 연결 완료 커밋과 배포 대상 커밋을 고정한다. 스테이징에서 이미 지급된 주문 재전송, 신규 결제·구독 취소·환불, 순위 제출·재전송·이전 저장 복구를 확인한다. 계정 연결 정보가 없는 기존 Play 주문 복원 절차도 확정한다. 기존 구독이 있는 사용자에게 새 경로만 먼저 강제하지 않는다.
2. 승인 후 스테이징에서 Android Publisher API와 런타임 서비스 계정의 주문 권한, `play-billing-rtdn` 발행 주체를 확인한다. `tools/rank-verifier/Dockerfile`을 저장소 루트 컨텍스트로 빌드해 비공개 Cloud Run에 배포한다. Functions 실행 계정만 호출 권한을 갖게 하고 `RANK_VERIFIER_URL`에 검증기 주소를 지정한다. 도전 날짜 시드와 코어 커밋을 앱과 맞춘다.
3. 스테이징 승인 기록을 확인한 뒤 운영 Functions 및 Firestore 규칙을 명시적으로 배포한다. 결제·순위·저장 전환을 한 번에 켜지 않는다. 도전 재생 서비스와 거부 이유를 먼저 확인하고, 결제·복원은 실제 Play 테스트 주문에서 지급 저장과 소비 확인이 분리되는지 본다. 운영에 테스트 구매 허용 설정을 넣지 않는다.
4. 되돌릴 때 먼저 앱에서 해당 새 경로 진입을 닫는다. Cloud Run은 직전 정상 리비전으로 트래픽을 되돌리고, Functions는 배포 전 기록한 정상 커밋을 다시 배포한다. L1 재생 검증기가 불안정하면 검증이 없는 구버전 제출 함수는 재배포 목록에서 빼고, 검증이 복구될 때까지 발급·제출 호출을 서비스 권한에서 차단한다. 현재 코어가 검증 오류를 받을 때 순위에 적지 않는 동작을 확인한다. 서버에 기록한 구매 원장, 환불 상태, 저장 세대와 revision은 삭제하지 않는다. 관리 저장이 생긴 계정의 직접 쓰기를 열어 주는 Firestore 규칙으로 후퇴하지 않는다.

승인 후 위 순서대로 지정한 환경의 값을 사용한다. `DEPLOY_PROJECT`, `VERIFIER_IMAGE`, `VERIFIER_SERVICE`, `VERIFIER_REGION`은 배포 기록에서 확정하고 어떤 값도 저장소에 넣지 않는다.

```sh
docker build -f tools/rank-verifier/Dockerfile -t "$VERIFIER_IMAGE" .
docker push "$VERIFIER_IMAGE"
gcloud run deploy "$VERIFIER_SERVICE" --project "$DEPLOY_PROJECT" --image "$VERIFIER_IMAGE" \
  --region "$VERIFIER_REGION" --concurrency 4 --no-allow-unauthenticated
firebase deploy --project "$DEPLOY_PROJECT" --only functions:beginWeeklyL1,functions:submitWeeklyL1
firebase deploy --project "$DEPLOY_PROJECT" --only functions:playEntitlement,functions:verifyPlayPurchase,functions:finishPlayDelivery,functions:receivePlayPurchase,functions:reconcileVoidedPlayPurchases
firebase deploy --project "$DEPLOY_PROJECT" --only firestore:rules
```

원본은 `ccr-balance-port`의 `docs/balance/play-verification.md` §1·§3과 `docs/balance/ranked-server.md` §2다. 이 절은 실행 순서이며 현재 상태는 사용자 승인 대기다.
