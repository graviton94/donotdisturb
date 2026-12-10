# 미루 그림 사용처

앱이 어느 순간에 어느 그림을 보여 주는지 한 장에 모았다. `python3 tools/game-page/art_map.py`가 게임 코드에서 뽑아 쓴다. 손으로 고치지 말 것.

- 대화 컷: 앱 `img/ui/mascot-f/<id>.webp`. 자리(좌·중·우)는 컷마다 고정이다. 규칙은 `persona.md`.
- SD 스티커: 앱 `img/ui/mascot/<id>.webp`. 플레이 중에는 SD, 게임을 멈추고 마주 보면 대화 컷.
- `대화 장면`은 지금 대화 화면을 띄우는 순간(`VN_FULL`)이다. `대화 장면(예비)`는 컷이 정해져 있지만 지금은 SD 한마디나 그 화면 안내로 대신한다.

## 타이틀

- `title-loop/l1`·`l2`: 타이틀 반복 연출(폰 보는 미루 → 놀란 미루). title_v3는 canon/miru-title.webp에만 보관.

## 대화 컷

| 그림 | 어디서 | 키 | 대사 |
|---|---|---|---|
| f11 | 대화 장면(예비) | `world_greet` |  |
|  | 대화 장면(예비) | `unlock_attendance` | 오늘 출석 선물을 챙겨 볼까요? |
|  | 온보딩 (중) | `greet` | 띵동! 저는 비서 미루예요. |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f12 | 대화 장면(예비) | `world_home` |  |
|  | 대화 장면(예비) | `tutorial_buy` | 상점에서 첫 앱을 데려와 봐요. |
|  | 대화 장면(예비) | `unlock_deck` | 판에 나올 앱을 덱에서 골라요. |
|  | 대화 장면(예비) | `unlock_power_bank` | 보조배터리 챙기니 든든하네요. |
|  | 대화 장면 | `unlock_event_cards` | 이벤트 카드로 판을 바꿔 봐요. |
|  | 대화 장면(예비) | `unlock_book` | 도감에 새 앱이 기록됐네요. |
|  | 대화 장면(예비) | `unlock_cloud` | 클라우드 동기화가 가능해졌어요. |
|  | 대화 장면(예비) | `unlock_data_shop` | 모은 데이터는 여기서 써 봐요. |
|  | 대화 장면(예비) | `unlock_pass` | 켜진 패스 혜택을 확인해 봐요. |
|  | 온보딩 (중) | `world` | 여기는 제 방, 아니 제 폰 속 세상이에요! |
|  | 온보딩 (좌) | `pop` | 같은 앱끼리 닿으면 펑! |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f13 | 대화 장면(예비) | `tutorial_chain` | 같은 앱끼리 닿게 밀어 봐요. |
|  | 대화 장면(예비) | `unlock_missions` | 벌써 오늘 미션 하나 해냈네요. |
|  | 온보딩 (좌) | `points` | 펑 할 때마다 포인트가 짤랑! |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f14 | 대화 장면(예비) | `tutorial_goal` | 다음 목표 앱을 노려 볼까요? |
|  | 대화 장면(예비) | `unlock_shop` | 상점에 새 이웃이 기다려요. |
|  | 대화 장면(예비) | `unlock_assists` | 이젠 알림창 자체도 키워요. |
|  | 대화 장면(예비) | `unlock_inbox` | 받을 선물이 모음함에 모였어요. |
|  | 대화 장면(예비) | `unlock_backup_shop` | 그 파일로 백업 상점을 열어요. |
|  | 대화 장면(예비) | `unlock_cloud_shop` | 구름 상점에서 써 봐요. |
|  | 대화 장면(예비) | `unlock_ads` | 광고 보상도 여기서 확인해요. |
| f15 | 대화 장면(예비) | `tutorial_swipe` | 이 줄을 쓱 밀어 볼까요? |
|  | 온보딩 (중) | `swipe` | 반짝이는 줄을 쓱 밀어 봐요! |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f16 | 대화 장면(예비) | `unlock_daily_challenge` | 도전 판, 본편이랑 또 다르죠? |
|  | 대화 장면(예비) | `unlock_spam_filter` | 스팸 필터로 스팸을 줄여 봐요. |
| f21 | 대화 장면 | `unlock_fever` | 드디어 기다리던 피버 차례예요! |
|  | 대화 장면 | `milestone_25` | 유리 너머로 박수 소리 들려요? |
|  | 대화 장면 | `milestone_50` | 우리, 완전 잘하고 있어요! |
|  | 대화 장면 | `milestone_75` | 여기까지 같이 온 거 최고예요! |
|  | 온보딩 (중) | `notice_yes` | 맡겨 주세요, 띵동 달려올게요! |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f22 | 대화 장면(예비) | `unlock_synergy` | 끼리끼리 두면 더 세져요! |
|  | 대화 장면(예비) | `unlock_leaderboard` | 기록은 순위표에서 봐요. |
|  | 대화 장면(예비) | `unlock_premium` | 앱에 반짝이는 별을 달아 봐요. |
|  | 대화 장면 | `first_sync` | 우와, 구름 위까지 닿았어요! |
|  | 온보딩 (중) | `pop_reaction` | 줄줄이 터지면 더 신나요! |
|  | 온보딩 (중) | `first_unlock` | 새 기능 열렸어요, 같이 봐요! |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f23 | 대화 장면(예비) | `unlock_pro` | 앱이 PRO로 변신해요! |
|  | 대화 장면(예비) | `unlock_achievements` | 우와, 첫 칭호를 달게 됐어요! |
|  | 대화 장면(예비) | `purchase_thanks` | 챙겨 줘서 정말 고마워요. |
| f24 | 대화 장면(예비) | `tutorial_upgrade` | 가진 앱을 더 튼튼하게 키워요. |
|  | 대화 장면(예비) | `unlock_upgrade` | 포인트로 앱도 키울 수 있어요! |
|  | 대화 장면(예비) | `unlock_growth` | 장기 성장 목표가 새로 떴어요. |
|  | 온보딩 (중) | `first_level` | 레벨 업! 포인트가 일했어요! |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f25 | 대화 장면(예비) | `unlock_game_apps` | 게임 앱 이웃들도 놀러 왔어요. |
|  | 대화 장면(예비) | `unlock_cosmetics` | 모은 조각으로 예쁘게 꾸며요. |
| f26 | 대화 장면(예비) | `tutorial_done` | 이제 저랑 본격적으로 치워요. |
|  | 온보딩 (중) | `high_five` | 우리 첫 펑! 하이파이브! |
|  | 온보딩 (중) | `handoff` | 이제 같이 싹 치워 봐요! |
|  | 온보딩 (중) | `return` | 왔다! 하나도 안 흘렸어요! |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `return` | 왔다! 하나도 안 흘렸어요! |
| f31 | 대화 장면(예비) | `world_pile` |  |
|  | 온보딩 (좌) | `alert_rain` | 히익, 알림이 와르르 쏟아져요! |
|  | 온보딩 (중) | `praise` | 히익! 안 놀랐어요, 쪼끔만요. |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f33 | 온보딩 (중) | `notice_no` | 힝, 그래도 옆에 있을게요! |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f36 | 대화 장면 | `first_down` | 히익, 앱이 멈췄어요! |
|  | 온보딩 (중) | `notice_unavailable` | 앗, 알림 스위치가 안 켜져요. |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f41 | 대화 장면(예비) | `unlock_battery` | 앗, 배터리가 조금 줄었어요! |
|  | 온보딩 (좌) | `notice_battery` | 참, 밀 때마다 배터리를 써요. |
|  | 온보딩 (중) | `notice_offer` | 다 차면 띵동 알려 줄까요? |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f43 | 대화 장면(예비) | `unlock_dnd` | 방해 금지 카드로 잠깐 쉬어요. |
|  | 대화 장면 | `event_start` | 잠깐, 한정 놀이가 열렸어요. |
| f44 | 대화 장면(예비) | `world_team` |  |
|  | 대화 장면(예비) | `unlock_interrupt_block` | 방해 차단 강화가 열렸어요. |
|  | 대화 장면 | `first_reset` | 짜잔, 백업 파일 딱 챙겼어요! |
| f45 | 대화 장면(예비) | `tutorial_offline` | 쉬는 동안에도 포인트가 모여요. |
| f51 | 대화 장면 | `season_start` | 새 꾸미기 시즌이 열렸어요. |
| f52 | 대화 장면(예비) | `unlock_reset` | 공장 초기화 문이 열렸네요. |
|  | 대화 장면 | `reset_intro` | 이게 바로 공장 초기화예요. |

## SD 스티커

| 그림 | 어디서 | 키 | 대사 |
|---|---|---|---|
| a01 | 플레이 중 | `bootAcct()` |  |
|  | 플레이 중 | `miruPoke()` |  |
|  | 플레이 중 | `purchase_thanks` | 챙겨 줘서 정말 고마워요. |
| a02 | 플레이 중 | `pointAt()` |  |
| a03 | 플레이 중 | `offerResumeGoal()` |  |
|  | 플레이 중 | `pointAt()` |  |
| a04 | 온보딩 스티커 | `pop` | 같은 앱끼리 닿으면 펑! |
| a05 | 온보딩 스티커 | `swipe` | 반짝이는 줄을 쓱 밀어 봐요! |
|  | 로딩 화면 | `swipe` | 알림 줄을 옆으로 밀어 정리해요. |
| a07 | 기능 열림 한마디 | `unlock_growth` | 장기 성장 목표가 새로 떴어요. |
|  | 플레이 중 | `fever, buy` | 짜잔, 피버 타임 시작이에요! |
| a08 | 기능 열림 한마디 | `unlock_missions` | 벌써 오늘 미션 하나 해냈네요. |
|  | 플레이 중 | `renderQuickHelp()` |  |
| a09 | 플레이 중 | `fever, buy` | 짜잔, 피버 타임 시작이에요! |
| a10 | 로딩 화면 | `synergy` | 같은 카테고리 앱을 넣으면 시너지가 생겨요. |
| a11 | 플레이 중 | `miruSay()` |  |
| b01 | 온보딩 스티커 | `pop_reaction` | 줄줄이 터지면 더 신나요! |
|  | 로딩 화면 | `match` | 같은 앱 알림이 맞닿으면 연쇄가 이어져요. |
|  | 플레이 중 | `c9, c6, c4` | 방금 화면 흔들려서 굴렀어요! |
| b02 | 플레이 중 | `lvShow()` |  |
| b03 | 온보딩 스티커 | `praise` | 히익! 안 놀랐어요, 쪼끔만요. |
|  | 플레이 중 | `c9, c6, c4` | 방금 화면 흔들려서 굴렀어요! |
|  | 플레이 중 | `buy` | 폰 속에 새 이웃이 왔어요! |
| b04 | 기능 열림 한마디 | `unlock_synergy` | 끼리끼리 두면 더 세져요! |
|  | 로딩 화면 | `fever` | 번개가 꽉 차면 눌러서 피버를 켜요. |
|  | 플레이 중 | `fever` | 짜잔, 피버 타임 시작이에요! |
|  | 플레이 중 | `fever, buy` | 짜잔, 피버 타임 시작이에요! |
| b06 | 플레이 중 | `c9, c6, c4` | 방금 화면 흔들려서 굴렀어요! |
| b08 | 기능 열림 한마디 | `unlock_daily_challenge` | 도전 판, 본편이랑 또 다르죠? |
| b09 | 기능 열림 한마디 | `unlock_achievements` | 우와, 첫 칭호를 달게 됐어요! |
|  | 온보딩 스티커 | `first_level` | 레벨 업! 포인트가 일했어요! |
|  | 로딩 화면 | `daily_challenge` | 일일 도전은 본편 배터리를 쓰지 않아요. |
|  | 플레이 중 | `best` | 방금 기록, 눈을 비볐잖아요! |
|  | 플레이 중 | `updateNoticeCover()` |  |
| b10 | 온보딩 스티커 | `alert_rain` | 히익, 알림이 와르르 쏟아져요! |
| b11 | 로딩 화면 | `fever_energy` | 피버 중에는 밀어도 배터리가 줄지 않아요. |
| c03 | 기능 열림 한마디 | `unlock_battery` | 앗, 배터리가 조금 줄었어요! |
| c04 | 기능 열림 한마디 | `unlock_power_bank` | 보조배터리 챙기니 든든하네요. |
|  | 온보딩 스티커 | `notice_battery` | 참, 밀 때마다 배터리를 써요. |
|  | 로딩 화면 | `charge` | 밀기를 쉬는 동안 배터리가 다시 차요. |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `mem_empty_tap` | 지금은 배터리 충전 중이에요. |
| c06 | 기능 열림 한마디 | `unlock_spam_filter` | 스팸 필터로 스팸을 줄여 봐요. |
|  | 로딩 화면 | `spam` | 스팸 알림이 끼면 이어지던 연쇄가 끊겨요. |
|  | 플레이 중 | `spam_block` | 짜잔, 벨 소리가 싹 멈췄어요. |
| c07 | 플레이 중 | `spam_call` | 앗, 스팸 전화였다니... |
| c08 | 플레이 중 | `crash` | 헤헤, 멈춘 앱이 다시 켜져요! |
| c10 | 플레이 중 | `fever_end` | 헥헥, 저 숨차요! |
| c11 | 기능 열림 한마디 | `unlock_interrupt_block` | 방해 차단 강화가 열렸어요. |
| c12 | 플레이 중 | `crash` | 헤헤, 멈춘 앱이 다시 켜져요! |
| d01 | 도크 버튼 안내 | `inbox` | 받기 |
|  | 플레이 중 | `reward` | 선물 쏙! 잘 챙겼어요! |
| d02 | 온보딩 스티커 | `points` | 펑 할 때마다 포인트가 짤랑! |
|  | 로딩 화면 | `return` | 자리를 비웠다가 돌아오면 수입을 정산해요. |
| d04 | 플레이 중 | `buy` | 폰 속에 새 이웃이 왔어요! |
| d11 | 기능 열림 한마디 | `unlock_game_apps` | 게임 앱 이웃들도 놀러 왔어요. |
|  | 기능 열림 한마디 | `unlock_cosmetics` | 모은 조각으로 예쁘게 꾸며요. |
|  | 플레이 중 | `offerResumeGoal()` |  |
|  | 플레이 중 | `fever, buy` | 짜잔, 피버 타임 시작이에요! |
|  | 플레이 중 | `cancelNextPointer()` |  |
| d12 | 기능 열림 한마디 | `purchase_thanks` | 챙겨 줘서 정말 고마워요. |
| g01 | 플레이 중 | `deck_card_empty` | 이벤트 카드 칸이 비어 있어요. |
| g02 | 플레이 중 | `inbox_empty` | 지금은 받을 선물이 없어요. |
| g04 | 도크 버튼 안내 | `up` |  |
|  | 플레이 중 | `cancelNextPointer()` |  |
| g05 | 기능 열림 한마디 | `unlock_reset` | 공장 초기화 문이 열렸네요. |
|  | 로딩 화면 | `factory_reset` | 공장 초기화로 받은 백업 파일은 다음 판에 써요. |
| g06 | 기능 열림 한마디 | `unlock_cloud` | 클라우드 동기화가 가능해졌어요. |
| g07 | 기능 열림 한마디 | `unlock_deck` | 판에 나올 앱을 덱에서 골라요. |
|  | 도크 버튼 안내 | `deck` | 덱 |
|  | 로딩 화면 | `event_cards` | 덱에 끼운 이벤트 카드가 판에 나타나요. |
| g09 | 기능 열림 한마디 | `unlock_book` | 도감에 새 앱이 기록됐네요. |
|  | 온보딩 스티커 | `first_unlock` | 새 기능 열렸어요, 같이 봐요! |
|  | 도크 버튼 안내 | `shop` |  |
|  | 로딩 화면 | `deck` | 덱에 장착한 앱에서 알림이 와요. |
|  | 플레이 중 | `shop_done` | 여기 있는 앱은 다 모았네요. |
|  | 플레이 중 | `updateNoticeCover()` |  |
| g10 | 도크 버튼 안내 | `menu` |  |
| g11 | 플레이 중 | `mrestTick()` |  |
| g12 | 플레이 중 | `mrestTick()` |  |
| h01 | 플레이 중 | `renderQuickHelp()` |  |
| h02 | 플레이 중 | `miruPoke()` |  |
| h03 | 플레이 중 | `lottoReels()` |  |
| i01 | 온보딩 스티커 | `high_five` | 우리 첫 펑! 하이파이브! |
| i02 | 플레이 중 | `onbHighFive()` |  |
| i03 | 플레이 중 | `pat` | 헤헤, 머리 쓰담 좋아요! |
| i04 | 플레이 중 | `miruPoke()` |  |
| i05 | 플레이 중 | `mem_idle_long` | 으음, 다음엔 뭐 밀까요? |
| i06 | 플레이 중 | `mem_idle_long` | 으음, 다음엔 뭐 밀까요? |
| i07 | 플레이 중 | `offerResumeGoal()` |  |
|  | 플레이 중 | `fever, buy` | 짜잔, 피버 타임 시작이에요! |
| i08 | 플레이 중 | `mem_long_away, return` | 오랜만이에요, 방 잘 지켰죠. |
|  | 플레이 중 | `miruPoke()` |  |

앱에 있지만 아무 데서도 안 쓰는 SD: 없음
코드가 부르는데 파일이 없는 그림: 없음
