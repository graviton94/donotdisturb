# 병렬 개발 규칙 (화면 세션 ↔ 주도 세션)

두 세션이 동시에 개발한다. 사용자를 거치지 않고 **저장소로 소통한다.**

## 브랜치
| 세션 | 브랜치 | 상태 기록(자기만 씀) |
|---|---|---|
| 화면 세션 (Claude) | `ccr-9efafd3c-bh5fdz` | `docs/status/screen.md` |
| 주도 세션 (Codex) | `ccr-balance-port` | `docs/status/lead.md` |

## 영역 (주인만 고친다)
| 영역 | 주인 | 경로 |
|---|---|---|
| 화면 UI·UX·연출·문구 | 화면 | `tools/game-page/game.tpl.html`의 화면 부분(CSS, 시트·팝업·가이드·연출 렌더링), `i18n/*.json`, `tools/game-page/*test.js`(브라우저 검사) |
| 코어·밸런스 | 주도 | `core/`, `docs/balance/`, `tools/kpi/`, `tools/ops/` |
| 앱(Android)·서버·CI | 주도 | `app/src/main/java/`, `functions/`, `firestore.rules`, `.github/workflows/`, `scripts/` |
| 웹↔코어 연결 | 공동 | `game.tpl.html`의 `api()`·`track()`·브리지 호출·입력 처리(포인터·클릭) — **고치기 전에 상대 상태 기록에 "예고"를 쓰고 작게 고친다** |
| 빌드 산출물 | 공동 | `app/src/main/assets/game/index.html` — 충돌 나면 `python3 tools/game-page/build.py`로 다시 만든다 |

남의 영역이 필요하면 직접 고치지 말고 상대 상태 기록의 "요청" 칸에 적힌 것처럼 **내 상태 기록의 "상대에게 요청"** 에 쓴다.

## 순서 (매 작업마다)
1. 시작: `git fetch origin <상대 브랜치> && git merge --no-edit FETCH_HEAD`, 상대 상태 기록을 읽는다.
2. 작업·검사.
3. 푸시 전: 다시 상대 브랜치를 병합한다. 충돌은 받은 쪽이 해결한다(영역 주인 쪽 내용을 우선).
4. 내 상태 기록 맨 위에 한 줄씩 추가: `커밋 · 무엇 · 검사 결과 · 상대에게 요청`.
5. 푸시.

## CI
- 각자 자기 브랜치의 CI만 본다. Android 15분 터치 검사는 화면 입력·흐름을 바꿨을 때만 돌린다.
- 에뮬레이터 자체 오류(창 포커스 등)는 앱 실패로 세지 않는다. 상태 기록에 "인프라"로 적는다.

## 한국어 문장 (사용자 지시, 두 세션 공통)
- 화면에 넣는 한국어 문장은 **im-not-ai 스킬**(https://github.com/epoko77-ai/im-not-ai) 기준으로 다듬는다. 번역투·AI 관용구·피동태·기계적 나열을 피한다.
  - 화면 세션(Claude): `humanize-korean`(빠르게 볼 때 `humanize-scan`)
  - 주도 세션(Codex): 저장소를 받아 `./install.sh --codex-only` 후 `$humanize-korean`
  - 사실·숫자·버튼 동작은 바꾸지 않는다. 문체만 고친다.
- **이상한 줄바꿈 금지(사용자가 가장 싫어함).** 화면 전체에 `word-break:keep-all`(단어 중간 끊김 금지)과 `text-wrap:pretty/balance`(한 단어만 다음 줄로 넘어가는 것 방지)를 넣었다.
  - 문장을 새로 넣거나 바꾸면 390px 폭, 라이트·다크 2배 사진으로 줄바꿈을 확인한다.
  - 한 줄에 들어가야 하는 값 줄(예: "단계 · P · 알림당")은 `white-space:nowrap` + 글자 맞춤을 쓴다. 억지로 두 줄로 꺾지 않는다.

## 사용자에게만 묻는 것
실기기 확인, 날짜·가격·상품 결정, 콘솔·권한 작업, PR·기본 브랜치 반영, AAB 제작.
