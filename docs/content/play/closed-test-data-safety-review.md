# 비공개 테스트 계측 데이터 보안 검토

## 1. Play 답안에 미치는 영향

기존 답안의 **앱 상호작용 · 분석**, **구매 내역 · 분석**, **기기 또는 기타 ID · 분석** 항목으로 비공개 계측 범위를 설명할 수 있다. 신규 계측은 어떤 플레이 행동이 성공했는지와 추천·보상 이후 시간을 더 자세히 센다. 이번 변경 때문에 추가할 데이터 종류나 처리 목적은 확인되지 않았다. Play Console에서는 저장소 CSV의 항목이 현재 제출한 답안과 같은지 대조한다.

| 경로 | 실제 보내는 값 | 기존 답안 |
|---|---|---|
| 세션·진행·추천·보상·동기화 | 임의 세션 ID, 조작 가능 시간, 레벨·배터리, 지갑·파일·GB의 로그값, 앱/카드/행동 ID, 클릭·지급 성공 여부와 집계 수 | 앱 활동 → 앱 상호작용, 분석 |
| `ct_purchase_view`·기존 `purchase_granted` | 공용 상품 ID와 지급 분류, 최초 또는 갱신 플래그 | 구매 내역과 앱 상호작용, 분석. 영수증 검증은 기존 구매 흐름 |
| `ct_cohort` | 동일 빌드의 모든 설치에 같은 테스트 빌드 명칭 또는 버전, 예 `closed-01` | 앱 상호작용을 빌드별로 집계하는 분석 속성 |
| Firebase export 자동 식별자 | `user_pseudo_id`로 설치 단위 집계. 화면이 임의 생성한 세션 ID와 구분 | 기기 또는 기타 ID, 분석 |

구매 내역과 앱 상호작용의 기존 목적 표기는 유지한다. 새 이벤트의 사용 목적은 첫 10분 진행과 반복 동기화 분석이다. 광고 개인화나 광고 대상 선정을 위한 경로를 이번 변경에서 추가하지 않았다.

## 2. 개인 식별 정보와 구매 토큰

- 화면의 신규 계측 20종과 공통 필드는 명시된 숫자·상태·카탈로그 값으로 구성된다. 이메일, 실제 표시 이름, Firebase UID·카카오 계정 ID, 광고 ID 원문, 구매 토큰·주문 번호·영수증, 원시 저장 JSON을 이벤트 파라미터로 넘기는 호출은 찾지 못했다. `ct_cohort`는 계정 값이 아닌 빌드 속성에서 온다. 속성에는 개인별 표식이나 이름을 쓰지 않는다.
- Kotlin의 `Telemetry.event`는 전달받은 키를 Bundle에 넣는 전달 계층이다. 데이터 보안 판단은 허용된 20종의 **현재 호출 경로**에 근거한다. 새 호출을 만들 때 값의 출처도 확인해야 한다. Firebase의 가명 설치 식별자와 SDK 자체 수집은 기존 신고 범위에 남는다.
- 로그인 시 이름·이메일·계정 식별자가 Firebase Auth/Firestore에 쓰이는 기존 앱 기능, Play Billing 토큰이 지급·중복 방지에 쓰이는 기존 거래 흐름은 별도다. 사용자가 선택한 로그인과 구매를 기준으로 기존 답안을 유지한다.
- 검토 범위는 저장소의 계측 호출과 현재 답안 프로필이다. Play Console에 실제 저장된 최신 응답, Firebase Console의 연동·광고 설정은 이 문서의 코드 대조 범위 밖이다.

## 3. 원본

- `ccr-9efafd3c-bh5fdz`의 `6be9650`, `docs/status/screen.md` 「12/4 첫 10분 표시 상한」과 「12/4 비공개 테스트 화면 연결」, `tools/game-page/game.tpl.html`의 `ctCommon`, `ctEvent`, `ctObserve2`, 결제 화면 열기. [계측 목록과 값](../../balance/telemetry-events.json)
- `ccr-balance-port`, `docs/content/play/play-console.md` §2-2와 `docs/content/play/profile_donotdisturb.json`의 `types`. [현재 답안](play-console.md#2-2-데이터-보안--csv) · [CSV 원본 프로필](profile_donotdisturb.json)
- `ccr-balance-port`, `app/src/main/java/com/graviton94/notificationcleaner/GameBridge.kt`의 `trackGrant`·`log`, `app/src/main/java/com/graviton94/notificationcleaner/platform/Telemetry.kt`의 `event`와 `platform/Billing.kt`의 거래 지급·승인. [Firebase Android SDK 신고 안내](https://firebase.google.com/docs/android/play-data-disclosure) · [Play 데이터 보안 항목 안내](https://support.google.com/googleplay/android-developer/answer/10787469)
