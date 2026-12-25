# 로그인 · 클라우드 저장 · 결제 (11-26)

전체 설계, 정할 것, 순서는 [서버 설계](server-design.md).

게임은 **게스트로 끝까지 플레이 가능**. 로그인은 진행 백업·기기 이동용. 결제는 Google Play 결제만.

## 1. 구조

| 부분 | 어디 | 하는 일 |
|---|---|---|
| Google 로그인 | `platform/Account.kt` | Credential Manager → ID 토큰 → Firebase Auth. 웹 클라이언트 ID는 google-services.json의 `default_web_client_id` |
| 카카오 로그인 | `platform/Account.kt` + `functions/main.py` `login` | 카카오 SDK 액세스 토큰 → Cloud Function이 카카오에 확인 → Firebase 커스텀 토큰(uid `kakao:<회원번호>`). 다른 카카오 앱 토큰 거부. `KAKAO_APP_ID`가 없으면 카카오 로그인 전체 거절 |
| 클라우드 저장 | Firestore `users/{uid}` = `{save, level, savedAt, app, phone, rev}` | 로그인 직후: 클라우드 없음 → 이 폰 진행 업로드 / 이 폰이 새 게임 → 클라우드 불러오기 / 둘 다 있음 → 플레이어가 고름. 이후 바뀐 것만 15분마다·앱 나갈 때 백업. 다른 폰이 먼저 저장했으면 덮어쓰지 않고 다시 고르게 함 |
| 계정 삭제 | 설정 › 계정 › 계정 삭제(두 번 누르기) → `deleteAccount` | 클라우드 저장과 Firebase 사용자 삭제. 이 폰 게임은 게스트로 남음 (Play 정책: 앱 안 삭제) |
| 규칙 | `firestore.rules` | `users/{uid}`는 본인만, 필드·크기 제한, 나머지 전부 금지 |
| 결제 | `platform/Billing.kt` (Play Billing 8) | 페이지 `Game.purchase` → Play 결제창 → **코어가 지급**(`WebSession.grantPurchase`, claim id 1회) → 저장 → 소비(일회성) / 확인(구독). 앱 재시작·복귀 때 미처리 결제 복구 |
| 가격 표시 | `Game.store()` | Play 현지 가격(₩, $ …)을 화면에 표시. Billing이 없으면(브라우저·개발) 기존 테스트 지급 |

claim id: 일회성 = `play:<purchaseToken>`, 구독 = `play:<orderId>`(갱신마다 새 주문 번호 → 30일씩 지급).

## 2. 상품 (`tools/play/products.json` ↔ `Billing.kt PRODUCTS`)

| Play ID | 종류 | ₩ | 코어 |
|---|---|---|---|
| data_100 · data_540 · data_1200 · data_3700 · data_8600 · data_16800 | 일회성(소비) | 2,200 · 5,900 · 12,000 · 33,000 · 69,000 · 119,000 | buyData |
| starter_pack | 일회성 | 2,500 | buyStarter (설치 후 48시간) |
| rookie_pass | 일회성 | 3,300 | buyRookie (7일 매일 지급) |
| pass_monthly · pass_turbo · pass_ultra | 구독 P1M, 기본 요금제 `monthly` | 5,500 · 33,000 · 99,000 | buyPass (상위 패스는 차액 결제로 교체) |

가격·구성을 바꾸면 밸런스 세션이 코어 수치와 이 표를 함께 갱신 → `Play products` 워크플로 다시 실행.

## 3. 배포 · 실행 순서

1. **Functions** (`.github/workflows/functions.yml`, 푸시 때 자동): Kakao `login`, `deleteAccount`, Firestore 규칙.
   - 서비스 계정 권한 추가 필요: **서비스 사용량 관리자(Service Usage Admin)** — API 사용 설정용.
   - `FIREBASE_SERVICE_ACCOUNT`와 앱의 `GOOGLE_SERVICES_JSON`이 같은 Firebase 프로젝트여야 함(워크플로가 검사).
   - 카카오 로그인용: 함수 실행 계정(`<프로젝트번호>-compute@developer.gserviceaccount.com`)에 **서비스 계정 토큰 생성자** 권한(워크플로가 경고로 알려 줌).
2. **AAB** (`android-aab.yml`): 결제 권한 포함 빌드 → 사용자가 Play Console 내부/비공개 테스트에 **첫 업로드**.
3. **상품 등록** (`Play products` 워크플로, 수동 실행): 위 표 그대로 생성·갱신, 구독 기본 요금제 활성화.
4. **Play 앱 서명 키 해시**를 카카오 개발자 콘솔에, SHA-1을 Firebase에 추가 (첫 업로드 뒤 Play Console › 앱 무결성).
5. 라이선스 테스터(Play Console › 설정 › 라이선스 테스트)에 테스트 계정 추가 → 실제 결제 없이 결제 흐름 시험.

## 4. 주간 순위 (11-28)

| 부분 | 어디 | 하는 일 |
|---|---|---|
| 보드 | Firestore `weekly/{ISO주}-L1/scores/{주별 가명}`(일일 도전), `-C1`(주간전) | 주마다 새 보드. 모양은 `docs/balance/api-changes.md` 주간전 3번 |
| 제출 | 도전 끝 → `Game.rankSubmitRun` → Functions `submitWeeklyL1`·`submitContest` (밀기 기록을 다시 돌려 확인) | 로그인한 플레이어만. 이름은 주마다 바뀌는 가명(`#a1b2c3`), 계정 이름·이메일은 쓰지 않음 |
| 조회 | 일일 도전 시트 → `Game.rankTop` → 리그 요약 문서 `tops/{리그}` 하나 + 내 기록. 상위 20과 내 순위(50위 밖은 "약 N위"). 밀기 기록판은 `Game.rankGained` → `tops/all` 상위 50 | 게스트도 볼 수 있음 |
| 규칙 | `firestore.rules` | 요약 문서와 기록 한 건씩만 읽기 공개, 목록은 닫힘, 쓰기는 Functions만 |
| 삭제 | `deleteAccount` | 참가한 모든 주의 본인 기록도 지움 |
