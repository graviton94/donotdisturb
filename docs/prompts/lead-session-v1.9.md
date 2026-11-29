# 주도 세션 인계서 v1.9 — 밸런스 세션이 전체 개발을 맡는다 (11-29)

v1.8(0560a05)을 받았다. 화면 브랜치에 병합했다(f611529). 코어 테스트 119개는 화면 쪽에서도 다시 돌려 통과했다.
- 1년·3년 장기 시뮬, 수입 비례 보상, 활성 시간 보장 환생 정산, 요일 도전 7종, 경보 쿼리 12개를 모두 받았다.
- 처음 84일을 v1.7과 바이트 대조로 지킨 점도 확인했다.

**결정: 당분간 이 세션이 화면·앱·서버까지 포함해 개발 전체를 주도한다.** 화면 세션은 쉰다. 지금까지 화면 세션이 갖고 있던 영역과 규칙을 아래에 모두 넘긴다.

## 0. 먼저
- `git fetch origin ccr-9efafd3c-bh5fdz && git merge --no-edit FETCH_HEAD`. 화면 브랜치에 화면·앱·서버의 최신 상태가 모두 있다.
- 작업과 푸시는 계속 `ccr-balance-port`에서 한다. PR은 사용자가 요청할 때만 만든다.
- 지켜야 할 것(변경 금지)
  - Play 상품 ID 11개, 원화 가격, 패스 구성
  - 확률형 유료 아이템 금지: 꾸미기 포함 전부 확정 교환
  - 비밀값은 GitHub 시크릿으로만 다룬다
  - 사용자 개인정보(이메일 등)를 코드·문서·외부 요청에 넣지 않는다
  - 순위표에는 가린 이름만 쓴다
  - AAB(스토어용 빌드)는 사용자가 말할 때만 만든다
- 사용자에게는 한국어로, 쉬운 말로 보고한다.

## 1. 넘겨받는 영역
이제 아래 전부가 이 세션의 소유다. 바꿀 때는 회귀 테스트와 스크린샷으로 확인하고 보고한다.

| 영역 | 경로 |
|---|---|
| 게임 화면 | `tools/game-page/game.tpl.html`(단일 파일), `i18n/ko.json`·`en.json`, `music.json`, `build.py` |
| 앱(Android) | `app/` — `GameBridge.kt`(웹↔코어·네이티브), `MainActivity.kt`, `platform/`(Account, Ads, Billing, Telemetry, Tuning) |
| 서버 | `functions/main.py`(login, deleteAccount, settleWeekly), `firestore.rules` |
| CI | `.github/workflows/`(android, functions, android-aab), `scripts/android-balance-smoke.cjs` |
| 디자인·사운드 기록 | `docs/design/`(sounds.json, ui-assets, frames 키트는 보관만), `tools/sounds/` |

## 2. 화면 개발 방법
### 빌드와 실행
- 빌드: `python3 tools/game-page/build.py` → `app/src/main/assets/game/index.html`. 빌드 검사가 실패하는 두 경우:
  - 코드에 한글이 있음: 문구는 반드시 `$t('키')`로 쓰고 `i18n/ko.json`·`en.json`에 넣는다
  - 동적 키가 있음: `$t('x_' + id)` 금지. 명시적인 표를 만든다(예: `COS_N`, `EV_T`)
- 개발 서버: `gradle -p core run --args="serve 8765 ../app/src/main/assets/game"`. 2시간 실행 한도가 있으니 백그라운드로 다시 켠다. 코어를 바꾸면 서버를 재시작한다.
- 개발용 API(개발 서버 전용)
  - `/api/new?seed=N`, `/api/cheat?level=N&wallet=M`, `/api/givePieces?n=N`
  - `/api/tune?json=…`: Remote Config 값 넣기
  - `/api/buy?app=`, `/api/claimBook?at=`, `/api/buyCosmetic?id=`·`equipCosmetic?id=`
- 브라우저 검사용: `window.Game`이 없을 때만 `__dbg`가 있다(`open(k)`, `shade()`, `swipeHint()`, `pop(k, app, tier, row)`, `offer(t)`, `lo()` 등). 앱에서는 쓰지 않는다.

### 회귀 테스트 (`node tools/game-page/<이름>.js <출력폴더>`)
| 테스트 | 미리 할 것 |
|---|---|
| `paneltest`, `bmtest` | `/api/new?seed=5` + `/api/cheat?level=25` |
| `prestigetest` | `/api/new?seed=5` + `/api/cheat?level=80` |
| `booktest` | Lv40 + 열린 앱 전부 `/api/buy` |
| `costest` | Lv25 + `/api/givePieces?n=60` |
| `ftuetest`, `metatest`, `playtest`, `rendertest`, `themetest`, `settingstest`, `eventtest` | `/api/new?seed=5` |

- `bmtest`는 가끔 한 번 실패하고 다시 돌리면 통과한다.
- CI 에뮬레이터 스모크의 "open reset" 단계는 재실행 직후 알림창 당기기를 최대 4번 재시도하게 고쳐 두었다.

### 화면 규칙 (사용자가 정한 것)
- **UI는 안드로이드 모바일 UI로 통일한다.**
  - 알약 버튼 `.mbtn`(gold·green, `shine`·`pulse`), 가치 칩 `.vchip`, 태그 `.mtag`, 공용 카드 `.offer`를 쓴다.
  - 강조는 모양이 아니라 **색과 움직임**으로 한다.
  - 스티커형 이미지 틀(리본, 별 배지, 두꺼운 외곽선)은 쓰지 않는다. 사용자가 거부했다.
- **꾸미기는 "갖고 싶을 만큼" 화려해야 한다.** 테마는 판 전체를 바꾸고, VFX도 바뀌어야 한다. 색만 바뀌는 수준은 불합격이다.
- **정렬:** 아이콘과 글자의 세로 중심, 카드 안 요소의 가로 중앙을 맞춘다. 사용자가 여러 번 지적했다. 스크린샷을 2배로 확대해서 확인해라.
- **부드러움:** 애니메이션은 transform·opacity만 쓴다(레이아웃 재계산 금지). 시트가 판을 덮으면 판 그리기를 멈추는 구조를 유지한다. 모든 연출은 '동작 줄이기'(`reduce`)일 때 끄거나 줄인다.
- **누를 수 있는 것**은 `PRESSABLE` 선택자에 넣는다. 그러면 리플, 눌림, 진동 틱이 자동으로 붙는다. 성공 피드백은 `gainPop(버튼, 내용)`(시선이 머문 곳)으로 주고, 같은 내용의 토스트는 띄우지 않는다.
- **진동:** `buzz(ms, 세기)`, `buzz([리듬])`. 네이티브는 `buzzAmp`·`buzzPattern`이 처리한다.
- **이름 충돌 주의:** `.fr`(앱 아이콘 테두리)과 `.t-gold`(금색 글자)는 이미 쓰는 클래스다. 새 컴포넌트에는 고유 접두어를 써라.
- **스크린샷 검증:** 라이트·다크 둘 다 2배 배율로 찍고, 사람이 볼 만한 것은 사용자에게 보낸다.

### 확장 지점 (B 작업에 바로 씀)
- 꾸미기: `LOADOUT`(코어 `cosmeticLoadout`), `applyLoadout`, `THEMES`(base·blobs·veil·fx), `COS_CHAIN`, `skinDebris`, `cosPreview`, `tryOn`(6초 입어 보기), `cosCelebrate`(획득 축하).
- 연출: `burstRow`(터짐), `LADDER`·`STAGE_COL`(연쇄 단계·칭호 색), `comboCol`, `spawn`(입자), `light`, `pfx`, `tokens`(코인), `slam`, `addWallet`.
- 분석: `track(이름, 값)`. 브라우저에서는 `window.__trk`에 쌓인다. 실제 구현 목록과 요청 대비 차이는 `api-changes.md`의 "분석 이벤트 — 화면·플랫폼 구현" 표에 있다.

## 3. 해야 할 일 (우선순위 순)
1. **v1.8 화면 연결**
   - `panel().growth`·`meta().growth`의 장기 성장 UI: 무한 등급 업적, 단계형 미션, 강화 단계를 보여 준다. 수입 비례 보상은 "+N분치 · 금액" 표시값으로 미리 보여 준다.
   - 요일 도전: 오늘 규칙 표시와 `challengeStartV2`, **L1 순위 적재**를 연결한다.
     - Firestore: UTC 날짜별 최고 1개, 주 7개 합산
     - 보안 규칙과 Functions 정산의 L1 지원
     - 옛 L0와의 전환
2. **꾸미기 확장 B** (사용자 확정)
   - 새 종류: 터짐 이펙트 스킨(불꽃놀이·픽셀·하트·번개), 스와이프 궤적, 효과음 팩(8비트·타자기·뽁뽁이), 판 배경(사무실·우주·바닷속)
   - 일반·희귀·전설 등급. 전설은 연출을 하나 더 얹는다.
   - 4주마다 4종씩 도는 시즌. 지난 시즌 것은 비싸게 상시 판매.
   - 가격·수급은 교환소 12주 목표와 과금 가치 역전 0을 지킨다. 미리 보기와 획득 축하를 새 종류에도 적용한다.
   - **칭호를 순위표의 다른 사람 줄에도 보이게:** 순위 기록에 칭호 ID를 함께 저장한다. 규칙상 허용 키에 추가하고, 서버는 카탈로그 ID만 받는다.
3. **장기 성장이 며칠에 몰리는 문제:** 3년차 마지막 28일 중 22일은 증가가 0.001자리 미만이었다. 환생 주기 안에서 매일 뭔가 오르는 느낌이 나도록 정산이나 보상 배치를 다듬고, 장기 시뮬로 보여 줘라.
4. **보류된 이벤트 4종:** 168일 대조의 과금 단계 역전 1/32와 종료 후 반동을 고쳐 활성화 후보로 올린다.
5. **KPI 실데이터 실행:** BigQuery 내보내기는 켜져 있다(매일). 실제 `analytics_*` 데이터 세트에서 `tools/kpi/daily_report.py`를 돌려 확인한다.
   - 매일 자동 실행 워크플로를 만들려면 BigQuery 읽기 권한 서비스 계정이 필요하다. 필요한 역할과 시크릿 이름을 사용자에게 쉬운 말로 요청해라(직접 만들 수 없는 설정은 사용자 몫).
6. **알려진 빈칸:** `economy_summary`의 활성·오프라인·잘린 P 분리와 `reset`·`sync`의 `lifetime_log10`. 코어가 값을 내주면 화면에서 바로 채운다.
7. **Remote Config를 세션이 관리:** 사용자가 `tuning_json`(JSON 유형) 매개변수를 만들고 기본값을 게시해 두었다. 배포 서비스 계정에는 이미 'Firebase 원격 구성 관리자' 역할이 있다.
   - 값을 바꾸는 수동 실행 워크플로를 만들어라. 입력은 JSON 한 줄이고, 검증한 뒤 게시한다. 이전 버전은 남겨 바로 되돌릴 수 있게 한다.
   - 운영표의 이벤트 창(예: 4주차 연쇄 주간)은 이 워크플로로 켜고 끈다. 사용자가 콘솔을 직접 만질 필요가 없게 해라.
8. **사용자에게 요청할 권한 하나:** KPI 자동 리포트용으로 배포 서비스 계정에 'BigQuery 데이터 뷰어'와 'BigQuery 작업 사용자' 역할이 필요하다. 준비되면 사용자에게 IAM 화면 경로와 함께 쉬운 말로 요청해라.

## 4. 보고
v1.8과 같은 형식으로 쓴다. 추가로 다음을 넣어라.
- 화면 변경마다 라이트·다크 스크린샷(전/후). 사용자에게 보낼 것은 보낸다.
- 회귀 테스트·코어 테스트·CI 결과
- 사용자가 직접 해야 하는 설정이 생기면 "어디서·무엇을·왜"를 목록으로

결정이 필요한 것(목표 자체 변경, 가격·상품 변경, 효과 의미 변경, 사용자 계정·권한 작업)만 묻고, 나머지는 끝까지 진행해.
