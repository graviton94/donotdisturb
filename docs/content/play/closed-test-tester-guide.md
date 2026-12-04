# 방해 금지! · 14일 비공개 테스트 안내

## 한국어

받은 **Google Play 참여 링크**를 초대받은 Google 계정으로 열고, 테스트에 참여한 뒤 Play에서 설치해 주세요. 14일 동안 테스트 참여 상태를 유지해 주세요. 휴대폰이 바뀌거나 재설치가 필요하면 진행 상태를 먼저 확인하고 운영자에게 알려 주세요.

| 기간 | 해 볼 것 |
|---|---|
| 1일차 | 새 설치 상태로 처음 10분을 평소처럼 플레이해 주세요. 미르의 안내로 한 줄을 밀고, 첫 앱 구매와 강화, 피버, 추천 버튼을 따라 해 보고 어디에서 다음 행동을 못 찾았는지 표시해 주세요. |
| 2~6일차 | 짧게 여러 번 접속하고, 충분히 자리를 비웠다가 돌아와 복귀 정산을 받아 보세요. 모음함의 조각 보상과 앱 강화가 각각 언제 도움이 됐는지 알려 주세요. |
| 7~13일차 | 쓰고 싶은 앱으로 덱을 바꾸고, 열린 기능을 자유롭게 써 보세요. 초기화가 열리면 유지되는 것과 사라지는 것이 안내만 보고 이해되는지 확인해 주세요. 이미 동기화 경험이 있는 저장을 제공받은 경우 반복 동기화까지 진행해 주세요. |
| 14일차 | 다시 켜고 싶게 만든 순간 하나와 가장 답답했던 순간 하나를 짧게 보내 주세요. 이전에 제보한 문제가 같은 버전에서 또 나왔는지도 알려 주세요. |

광고 시청과 결제는 선택입니다. 새 게임에서 14일 안에 동기화가 열리지 않아도 정상입니다.

### 보내는 방법

Play에서 이 앱의 **비공개 의견 보내기**를 사용하거나, 초대 메시지에 적힌 피드백 채널로 보내 주세요. 버전, 기기 모델·Android 버전, 대략적인 발생 시각과 시간대, 눌렀던 버튼, 기대한 동작과 실제 결과를 적어 주세요. 재현이 되면 같은 순서를 짧게 적어 주시면 됩니다. 필요한 화면만 첨부하고 이메일·계정 ID·결제 영수증이나 토큰은 가려 주세요.

### 피드백 질문

1. 첫 10분에 가장 오래 멈춘 때는 언제였고, 다음에 무엇을 해야 할지 무엇이 헷갈렸나요?
2. 추천 버튼이 보였을 때 눌렀나요? 눌렀다면 무엇이 일어났나요?
3. 선물이나 조각은 떴는데 앱을 사거나 키울 방법이 안 보인 순간이 있었나요?
4. 첫 앱 구매, 첫 강화, 첫 피버 중 바로 할 수 있었던 것은 무엇이고, 가장 늦거나 어려웠던 것은 무엇인가요?
5. 반복 동기화가 가능한 저장으로 플레이했다면, 다음 동기화까지 며칠이 걸렸고 어떤 잠금 문구가 가장 오래 남았나요?

## English

Open the **Google Play opt-in link** with the Google account that received the invitation. Join the test, then install the app from Google Play. Stay opted in for 14 days. If you need to reinstall or switch devices, check your saved progress and tell the organizer first.

| When | What to try |
|---|---|
| Day 1 | Play the first ten minutes naturally on a fresh install. Swipe a row with Miru, then try buying and upgrading your first app, starting Fever, and following a recommendation. Note any point where you could not tell what to do next. |
| Days 2–6 | Play a few short sessions and collect an away reward after a longer break. Tell us when inbox rewards helped and when an app upgrade helped. |
| Days 7–13 | Try a deck you like and explore newly available features. When factory reset opens, check whether the screen makes it clear what carries over. If you were given a test save that has already synced, try another cloud sync. |
| Day 14 | Send us one moment that made you want to come back and one moment that frustrated you. Mention if a previously reported issue happened again on the same version. |

Ads and purchases are optional. A new save can take longer than this test to unlock its first cloud sync.

### How to send feedback

Use the app’s **private feedback** option in Google Play or the feedback channel in your invitation. Include the version, device model and Android version, approximate time and time zone, what you tapped, and what you expected versus what happened. If it repeats, include the shortest steps you used. Crop or hide personal information in screenshots. Keep email addresses, account IDs, receipts and purchase tokens out of the report.

### Feedback questions

1. When did you spend the longest time stuck in the first ten minutes, and what made the next step unclear?
2. When you saw a recommendation, did you tap it? What happened after you tapped?
3. Did you see a gift or cosmetic piece reward while you could not see how to buy or upgrade an app?
4. Of your first app purchase, first upgrade and first Fever, which was immediate and which was slowest or hardest to find?
5. If your save could already repeat cloud sync, how many days did the next sync take and which lock message stayed visible the longest?

## 질문과 계측 연결 / Feedback-to-metric mapping

| 질문 / Question | 대조할 지표 / Metric |
|---|---|
| 1 · 첫 막힘 / Opening stall | 설치별 최장 실제 진행 공백 P90, 120초 초과 비율 · `opening_longest_gap_p90`, `opening_gap_over120_share` |
| 2 · 추천 / Recommendation | 유효 클릭 대기 P90, 60초 내 유효 클릭 없음 · `offer_click_p90`, `offer_no_valid_click_60_share` |
| 3 · 보상만 / Reward only | 실제 진행 공백 중 보상만 보인 시간 비율 · `reward_only_gap_share` |
| 4 · 첫 행동 / First actions | 첫 밀기에서 앱 구매·강화·피버까지 P90 · `first_app_p90`, `first_upgrade_p90`, `first_fever_p90` |
| 5 · 반복 동기화 / Repeat sync | 반복 간격 중앙값·P90, 마지막 잠금 조건 · `repeat_sync_days`, `ct_sync_gate.gate` |

질문 연결의 원본은 `ccr-balance-port`의 `778fe0b`, `docs/balance/closed-test-metrics.md` §3과 `docs/balance/closed-test-queries.sql`의 결과 열이다. [계측 기준](../../balance/closed-test-metrics.md#3-정상경고문제)
