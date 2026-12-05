# 비공개 테스트 계측표

## 1. 누가 어느 시점에 기록하나

이벤트 이름·필드·발행 조건은 같은 폴더의 [telemetry-events.json](telemetry-events.json) 원본을 따른다. `game_session_start`, `session_summary`, `app_first_buy`, `chain`, `level_up`, `reset`, `sync`, `purchase_granted`는 기존 이벤트를 보강한다. 첫 10분의 신규 이벤트는 `ct_*`를 사용한다. 계측 때문에 실제 게임 진행이나 보상 지급을 기다리지 않는다.

- 코어는 응답의 `state.telemetry` 또는 `snapshot().telemetry`로 현재 상태를 주고, 행동이 성공하면 `telemetryEvent`로 확정 결과를 준다. 이름·ID·길이 단위는 §4를 따른다.
- 화면은 실제 표시·탭·전경 시간을 기록한다. 추천이 계산되거나 숨은 DOM에 생성된 시점에는 노출을 기록하지 않는다. 게임 화면이 조작 가능하고 추천 실행 버튼이 보이는 시점부터 잰다. 같은 대상의 수입 숫자만 바뀐 경우는 기존 노출을 유지한다.
- 설치 첫 본편 밀기부터 조작 가능 시간 최대 600초를 집계한다. 조작 가능 시계 `input_ready_elapsed_ms`는 백그라운드, 밀기 연출, 대화 장면, 레벨업 전용 화면 동안 멈춘다. 판이나 시트를 자발적으로 둘러보는 시간은 포함한다. 600초 전에 종료하면 마지막 관측까지 집계하고 중도 종료로 따로 센다.
- 첫 밀기 전에 나간 설치는 가이드 이탈로 별도 집계한다. 일일 도전은 progress 계산에서 제외한다. 퍼널은 `ct_cohort`와 Firebase의 `user_pseudo_id` 단위로 분석한다. 내부·디버그와 비공개 릴리스가 섞이지 않도록 이 테스트에서는 `ct_cohort`로 빌드를 구분한다. 화면은 `info().cohort`를 우선 사용한다. 없으면 `v`를 `info().version` 앞에 붙이며, 개발 서버는 `dev`로 기록한다.
- 공통 필드와 각 이벤트 필드를 합쳐 Firebase 매개변수 25개 이내로 유지한다. 지갑·파일·GB는 양수일 때의 log10만 보내고 0일 때는 생략한다. 영수증·사용자 계정 ID·이메일·원시 저장은 수집하지 않는다.

실제 폭발이 있었던 본편 `chain`은 첫 조작 가능 10분 동안 전수로 남기고, 이후에는 5% 표본으로 남긴다. `sample_rate`는 각각 1과 0.05다.

## 2. 어떤 일을 실제 진행으로 세나

| 축 | 분류 |
|---|---|
| 실제 진행 | 성공한 앱 구매·유료 P 강화·PRO·카드·판 강화, 수동 피버 발동, 밀기 정산으로 오른 레벨, 공장 초기화, 클라우드 동기화 |
| 보상 | 출석, 도감, 성장 미션, 광고, 오프라인 복귀, 상점·패스 지급. 보상 정산 뒤 오른 레벨은 `level_up.source`로 구분한다. |
| 시간제 보상 | 첫 10분 꾸미기 조각. 수령 가능 상태와 실제 지급 모두 `progressClass=timed`로 기록한다. |
| 추천·입력 | 추천 노출·클릭, 첫 밀기, 연쇄. 진전으로 인정된 행동과 전후 맥락을 구분할 때 쓴다. |

같은 API 성공으로 산 앱 구매, 레벨업 등이 동시에 발생하면 진전 시각 하나로 집계한다. 실패·동일 영수증 재전송·입력 자동 재생은 표본에서 제외한다. PRO·카드·판 강화는 `ct_progress_buy`로 기록한다. 보상 이후 곧바로 실제 진행이 생겼는지는 별도 전환으로 본다. `claimAll`은 항목별 `claimed[].progressClass`를 사용한다. `opening` 항목의 지급 수는 조각 수다. 오프닝 보상 노출의 `offer_n`에는 `claimables[].offerN`을 쓴다. 이는 누적 해금 수에서 지급한 칸 수를 뺀 값이다. 모두 받기에는 `claimed[].offerN`, 개별 받기에는 `telemetryEvent.pieces`를 쓴다. 광고·도전의 `remaining`은 각 행동의 남은 횟수다.

## 3. 정상·경고·문제

[BigQuery 쿼리](closed-test-queries.sql)로 집계한다. [가짜 표본 검증과 열 정의](closed-test-queries.md)

P90은 관측값을 정렬한 뒤 90% 위치의 값이다. 시작과 관측 끝도 공백 경계에 넣는다. 초기 표본이 적으면 임계 구간과 함께 관측 수·분자를 표시한다. 진행·추천 수치는 10명 이상에서 판정하고, 그 전에는 원자료로 본다.

| 지표 | 정상 | 경고 | 문제 |
|---|---:|---:|---:|
| 첫 10분 실제 진행 공백, 설치별 최장 공백 P90 | ≤60초 | >60~120초 | >120초 |
| 첫 10분 실제 진행 공백 120초 초과 설치 비율 | ≤10% | >10~25% | >25% |
| 추천 노출 → 첫 유효 클릭, 조작 가능 시간 P90 | ≤20초 | >20~45초 | >45초 |
| 60초 안에 추천 클릭 없음 | ≤20% | >20~40% | >40% |
| 60초 초과 공백 중 보상만 보이고 비보상 추천이 없었던 시간 비율 | ≤10% | >10~25% | >25% |
| 첫 밀기 → 첫 앱 구매 / 첫 강화 P90 | 각각 ≤45초 / ≤60초 | >45~90초 / >60~120초 | >90초 / >120초 |
| 첫 밀기 → 첫 피버 P90 | ≤300초 | >300~420초 | >420초 |
| 첫 동기화, 달력 시간 | 21~42일 | 14~21일 미만 또는 >42~49일 | <14일 또는 >49일 |
| 두 번째부터 동기화 간격, 프로필별 중앙값 / P90 | 3~7일 / ≤9일 | 2~3일 미만 또는 >7~8일 / >9~10일 | <2일 또는 >8일 / >10일 |

추천 클릭 대기 분모에는 추천이 아예 뜨지 않은 구간을 섞지 않는다. 보상만 보인 비율은 중복 체크포인트를 접은 각 공백의 `reward_only_ms` 합계를 `gap_ms` 합계로 나눈다. 열린 시트는 클릭 성공으로 세고, 시트 안 실제 구매·강화 성공을 따로 센다. 시작·종료가 잘린 동기화 주기는 단순 평균에서 빼고 마지막 관측까지의 경과 시간과 막힌 조건을 보여 준다. 반복 동기화 P90은 프로필당 완료 10주기 이상에서 판정한다. 14일 테스트에서는 새 설치의 첫 동기화가 목표상 관측 창을 넘는다. 반복 동기화는 기존 진행 저장으로 시작한 별도 코호트와 장기 시뮬로 관찰한다. 두 코호트의 지표는 별도 표에 적는다.

| 관측 | 확인할 것 |
|---|---|
| 보상 간격은 짧은데 실제 진행 공백만 큼 | 추천 버튼이 보였는지, 추천의 종류·비용, 첫 구매와 첫 강화의 거절·이탈 시점 |
| 추천이 보이는데 오래 안 누름 | 문구·강조·추천 의미가 이해되는지, 눌렀는데 실패했는지 |
| 동기화 중앙이나 P90이 느림 | `reset_count`, `min_age`, `entry_level`, `level_growth`, `file_yield`, `no_payout` 체류를 각각 확인하고 재현한다. |

## 4. 화면↔코어 필드

`snapshot().telemetry`는 본편 상태를 읽는다. `walletLog10`은 JSON number, `runActiveMs`·`cycleActiveMs`는 밀리초, `lifetimeSwipes`는 통산 성공 밀기다. 레벨·에너지 등은 본편 값이다. `syncGate`는 `blocked` 목록과 `canSync`, `minResets`, `cycleAgeMs`(아는 경우), `levelDelta`·`yieldDeltaPermille`(완료 두 판을 비교할 수 있을 때)를 제공한다. `nextActions[0]`는 추천 후보이며 실제 노출은 화면이 판정한다.

```json
{
  "telemetryEvent": {"kind":"upgrade_buy","id":"memo","n":3},
  "state": {"telemetry":{"mode":"normal","level":9,"highest":9,"walletLog10":3.4,"energy":24,"lifetimeSwipes":19}}
}
```

`telemetryEvent.kind`는 `swipe`, `app_buy`, `upgrade_buy`, `pro_buy`, `card_buy`, `assist_buy`, `fever_start`, `reward_claimed`, `reset`, `sync`, `purchase_complete`다. 지출·보상 ID는 카탈로그 ID를 그대로 사용한다. 직접 받기의 코어 ID가 `growth:weekly`처럼 접두사를 가지면 `reward_kind=growth`, `reward_id=weekly`로 나눈다. `opening`은 `pieces`를 실제 지급 수로 보낸다. 도전·거절은 성공 기록을 내지 않는다. 공백·추천 노출·클릭·결제 화면 노출은 화면에서 발생한다. 코어 상승 전/후와 지급 결과는 각각 `levelUp`·`prestigeReceipt`·`claimed`를 함께 읽는다. 기존 결제 이벤트 `purchase_granted`를 전환 집계의 권위로 유지한다.

### 오프닝 보상과 빌드 이름

```json
{"claimables":[{"kind":"opening","id":"opening","progressClass":"timed","offerN":3,"reward":{"pieces":3}}]}
```

```json
{"version":"0.7.0","cohort":"closed-01"}
```

앱의 Gradle 속성 `-PDND_COHORT=closed-01` 또는 같은 이름의 환경 변수에서 빌드 이름을 받는다. 영문자·숫자·점·밑줄·하이픈 1~64자를 쓴다. 빈 값이면 `info()`에서 `cohort`가 생략되며 이 예시의 버전은 `v0.7.0`으로 기록된다.

## 5. 참고 원본

- `ccr-balance-port`의 `ca4cdd5`, `docs/balance/ux-overhaul-core-v3.md` §2~4. 시뮬의 50초 공백에는 시간제 꾸미기 조각이 포함된다. [UX 코어 검증](ux-overhaul-core-v3.md)
- `ccr-balance-port`의 `49b5e0f`, `docs/balance/progression-v3-followup.md` §5·§7. 초기화 리듬과 반복 동기화 관측 기준이다. [성장 후속 검증](progression-v3-followup.md)
- `ccr-balance-port`, `docs/balance/live-kpi.md` 「화면·플랫폼에 요청할 계측」·「v1.7 BigQuery」. 기존 수집을 유지한다. [라이브 KPI](live-kpi.md)

## 6. 미루 첫 플레이와 완충 복귀

[BigQuery 쿼리](kpi-sql/miru-opening.sql)의 `settings`에 빌드 코호트와 완료된 내보내기 날짜를 넣는다. 기존 첫 조작 가능 600초 지표와 함께 읽는다. 인트로부터 첫 밀기까지는 같은 세션의 전경 시계를 사용한다. 알림 선택부터 잠금이 풀리는 `wait`까지는 OS 대기도 포함한 실제 경과 시간이다. 첫 방전 카드를 본 뒤 5분~24시간 사이에 다시 전경에 들어오면 복귀로 세고, 24시간 전체를 관측하지 못한 설치는 복귀 분모에서 뺀다. 복귀율은 관찰값이다. 알림 자체의 효과는 별도 대조가 있어야 추정할 수 있다.

| 지표 | 첫 비공개 테스트에서 볼 값 |
|---|---|
| 첫 인사 → 첫 밀기 | 실제 밀기 도달률과 전경 P90. P90 45초 초과 시 단계별 체류와 이탈을 조사한다. |
| 알림 선택 → 본편 조작 | 허용·거절·건너뛰기·환경 불가별 잠금 해제 도달률과 P90. 1건이라도 응답 없거나 잠금이 남으면 로그로 재현한다. |
| 첫 방전 → 전용 도움 카드 | 본편 첫 방전 중 실제 카드를 본 비율과 카드가 조작 가능 600초 안에 뜬 비율. 이후 보인 카드는 별도 분모로 확인한다. |
| 첫 방전 카드 → 24시간 내 복귀 | 관측 24시간을 채운 설치별 복귀 비율. 완충 알림 게시와 알림 경로 소비는 별도로 표시한다. |

화면 연결 요청은 아래 세 건이다. 공통 코호트·세션 값은 기존 `ctEvent()`를 쓴다.

```js
// onbChooseReminder: after the guard, before calling the native bridge or going to handoff.
ctEvent('ct_miru_notice_choice', { result: accept ? 'accept' : 'skip' });
// maybeShowFirstMiruDepletion: after the dedicated help card opens successfully.
ctEvent('ct_miru_battery_help', { install_input_ms: CT.winDone ? 600000 : Math.min(599999, Math.round(CT.win)) });
// visibilitychange: did return from hidden to visible on the actual game, including short resumes.
ctEvent('ct_miru_foreground');
```

Android는 `ct_miru_reminder`의 `permission`, `first_depleted`, `posted`, `opened`를 기록한다. `opened`는 알림 경로가 화면에 전달된 시점이다. 실제 카드 열림은 화면 이벤트에만 기록한다. `ct_miru_reminder`의 데이터는 빌드 코호트, 종류, 상태, 권한 결과만 포함한다. [권한·발송 재현 절차](../qa/miru-reminder-device-check.md)
