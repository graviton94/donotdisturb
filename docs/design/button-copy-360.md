# 360px 버튼 문구와 정렬

## 1. 화면별 변경

| 화면 | 처리 |
|---|---|
| 판·도크 | 다음 행동 버튼과 미르 제안에 같은 마크업을 쓴다. 강화는 UP! 배지 하나, 나머지는 아이콘 하나를 사용한다. 도크의 5개 버튼은 아이콘 아래 한 줄을 가운데 맞춘다. |
| 시트·카드 | 공용 버튼의 한 줄 중앙 정렬과 좁은 화면 여백을 맞췄다. 시트의 상품 가격과 도감·알림창 타일은 제목·설명·값을 각각 한 줄로 둔다. |
| 팝업·확인·레벨업 | 팝업 행동과 레벨업 확인 버튼은 가운데 정렬과 한 줄 규칙을 공유한다. 레벨업의 해금 이름은 버튼 밖의 스크롤 영역에 둔다. |
| 빈 화면 | 받기함·앱 상점·덱은 안내 문장을 버튼과 분리하고 행동만 버튼 한 줄에 둔다. |
| 상점·패스 | 초심자 패스의 수령 상태를 줄였다. 월간·터보·울트라 가격 버튼은 한 줄 규칙의 예외다. 첫 줄에 가격, 둘째 줄에 30일과 원화 일일 환산가를 둔다. 각 줄은 가운데 정렬한다. |
| 설정 | 토글·언어 탭과 광고 동의·삭제 행동은 한 줄 정렬을 공유한다. 삭제의 영향을 설명하는 본문은 버튼 밖에 남아 있다. |

정적 소스 점검 기준이다. 360px에서 실제 폰트와 긴 앱 이름·금액·배율을 포함한 넘침은 화면 세션에서 확인한다. 다음 행동과 미르 제안은 공통 너비와 패딩을 잡고, 긴 값은 우선 글자를 줄인다. 그래도 넘칠 때만 말줄임을 쓰며 원문은 버튼 제목에 남긴다.

## 2. 문구 변경 전후

| 위치 | 키 | 한국어 전 → 후 | English before → after |
|---|---|---|---|
| 추천 구매 | `cta_buy` | 새 앱 · {0} → {0} 구매 | New app · {0} → Buy {0} |
| 추천 피버 | `cta_fever` | 피버 켜기! → 피버 켜기 | Start fever! → Start Fever |
| 추천 추가 강화 | `cta_more_up` | 강화 더 하기 → 추가 강화 | More upgrades → More Upgrades |
| 추천 초기화 | `cta_reset` | 공장 초기화할 때 → 초기화 보기 | Time to reset → View Reset |
| 추천 동기화 | `cta_sync` | 클라우드 동기화할 때 → 동기화 보기 | Time to cloud sync → View Sync |
| 추천 강화 | `cta_up` | {0} 강화 ▲ → {0} 강화 | Upgrade {0} ▲ → Upgrade {0} |
| 초기화 2차 확인 | `really_reset_tap_again` | 다시 탭하여 초기화 → 초기화 확인 | Tap again to reset → Confirm Reset |
| 동기화 2차 확인 | `really_sync_tap_again` | 다시 탭하여 동기화 → 동기화 확인 | Tap again to sync → Confirm Sync |
| 설정 광고 동의 | `ad_privacy_sub` | 맞춤 광고 동의를 다시 고르기 → 맞춤 광고 동의 변경 | Choose personalized-ad consent again → Edit Ad Consent |
| 설정 계정 삭제 | `delete_account_confirm` | 정말 삭제할까요? 한 번 더 누르기 → 계정 삭제 확인 | Really delete? Tap again → Confirm Deletion |
| 설정 게임 기록 삭제 | `erase_confirm` | 정말 지울까요? 한 번 더 누르기 → 게임 기록 삭제 확인 | Really erase? Tap again → Confirm Erase |
| 초심자 패스 수령 완료 | `claimed_today_back_tomorrow` | 오늘 받음 · 내일 또 → 오늘 받음 | Claimed today · back tomorrow → Claimed Today |

기존 문구 원본은 화면 브랜치 `ccr-9efafd3c-bh5fdz`의 `68143b8`, `tools/game-page/i18n/ko.json` 및 `tools/game-page/i18n/en.json`의 위 키다. [한국어 원본 위치](../../tools/game-page/i18n/ko.json) · [영어 원본 위치](../../tools/game-page/i18n/en.json)
