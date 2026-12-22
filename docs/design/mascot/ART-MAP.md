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
|  | 대화 장면(예비) | `unlock_attendance` | 출석 도장 찍고 가요! |
|  | 온보딩 (중) | `greet` | 안녕하세요, 비서 미루예요! |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f12 | 대화 장면(예비) | `world_home` |  |
|  | 대화 장면(예비) | `tutorial_buy` | 새 식구가 생겼어요! |
|  | 대화 장면(예비) | `unlock_deck` | 쓸 앱만 덱에 넣어요. |
|  | 대화 장면(예비) | `unlock_power_bank` | 보조배터리다! 든든해요. |
|  | 대화 장면 | `unlock_event_cards` | 이 카드, 꽤 말썽쟁이예요. |
|  | 대화 장면(예비) | `unlock_book` | 도감에 적어 뒀어요! |
|  | 대화 장면(예비) | `unlock_cloud` | 이제 동기화할 수 있어요! |
|  | 대화 장면(예비) | `unlock_data_shop` | 데이터는 여기서 써요. |
|  | 대화 장면(예비) | `unlock_pass` | 패스 켜졌어요! |
|  | 온보딩 (중) | `world` | 이 폰 알림은 제 담당이에요. |
|  | 온보딩 (좌) | `pop` | 같은 앱끼리 붙이면 펑! |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f13 | 대화 장면(예비) | `tutorial_chain` | 같은 앱끼리 붙게 밀어요. |
|  | 대화 장면(예비) | `unlock_missions` | 오늘 미션 하나 끝! |
|  | 온보딩 (좌) | `points` | 터뜨리면 포인트가 들어와요. |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f14 | 대화 장면(예비) | `tutorial_goal` | 다음엔 저 앱 데려와요. |
|  | 대화 장면(예비) | `unlock_shop` | 상점에 새 앱 들어왔어요! |
|  | 대화 장면(예비) | `unlock_assists` | 알림창도 키울 수 있대요! |
|  | 대화 장면(예비) | `unlock_inbox` | 선물은 여기로 모을게요. |
|  | 대화 장면(예비) | `unlock_backup_shop` | 백업 파일 쓸 데 생겼어요! |
|  | 대화 장면(예비) | `unlock_cloud_shop` | GB는 여기서 쓰면 돼요. |
|  | 대화 장면(예비) | `unlock_ads` | 광고 보면 선물 준대요. |
| f15 | 대화 장면(예비) | `tutorial_swipe` | 이 줄, 옆으로 밀어요. |
|  | 온보딩 (중) | `swipe` | 반짝이는 줄을 옆으로 쓱! |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f16 | 대화 장면(예비) | `unlock_daily_challenge` | 도전은 매일 새로 와요. |
|  | 대화 장면(예비) | `unlock_spam_filter` | 스팸, 딱 걸렸어요. |
| f21 | 대화 장면 | `unlock_fever` | 번개 꽉 찼어요! 피버예요! |
|  | 대화 장면 | `milestone_25` | 우리 꽤 멀리 왔네요. |
|  | 대화 장면 | `milestone_50` | 처음 온 날 기억나요? |
|  | 대화 장면 | `milestone_75` | 이제 알림 박사예요! |
|  | 온보딩 (중) | `notice_yes` | 네! 꽉 차면 바로 부를게요. |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f22 | 대화 장면(예비) | `unlock_synergy` | 비슷한 앱끼리 모아 봐요! |
|  | 대화 장면(예비) | `unlock_leaderboard` | 순위표에 우리 이름 있어요! |
|  | 대화 장면(예비) | `unlock_premium` | 앱에 별 달아 줄까요? |
|  | 대화 장면 | `first_sync` | 우리 데이터, 구름 탔어요! |
|  | 온보딩 (중) | `pop_reaction` | 줄줄이 터지면 더 벌어요. |
|  | 온보딩 (중) | `first_unlock` | 뭐가 열렸어요! 볼까요? |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f23 | 대화 장면(예비) | `unlock_pro` | PRO래요, 이름부터 멋져요! |
|  | 대화 장면(예비) | `unlock_achievements` | 칭호 생겼어요! 불러 드려요? |
|  | 대화 장면(예비) | `purchase_thanks` | 고마워요, 진짜로요! |
| f24 | 대화 장면(예비) | `tutorial_upgrade` | 봐요, 바로 더 벌죠? |
|  | 대화 장면(예비) | `unlock_upgrade` | 포인트로 앱 키워 봐요! |
|  | 대화 장면(예비) | `unlock_growth` | 새 목표 생겼어요! |
|  | 온보딩 (중) | `first_level` | 벌써 레벨 올랐어요! |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f25 | 대화 장면(예비) | `unlock_game_apps` | 게임 앱까지 왔어요! |
|  | 대화 장면(예비) | `unlock_cosmetics` | 조각 모아서 꾸며 봐요! |
| f26 | 대화 장면(예비) | `tutorial_done` | 이제 제대로 치워 봐요! |
|  | 온보딩 (중) | `high_five` | 손 주세요, 하이파이브! |
|  | 온보딩 (중) | `handoff` | 자, 이제 진짜 치워 봐요! |
|  | 온보딩 (중) | `return` | 왔네요! 알림 산더미예요. |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `return` | 왔네요! 알림 산더미예요. |
| f31 | 대화 장면(예비) | `world_pile` |  |
|  | 온보딩 (좌) | `alert_rain` | 앗, 잠깐만요, 너무 많아요! |
|  | 온보딩 (중) | `praise` | 방금 소리 들었어요? 펑! |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f33 | 온보딩 (중) | `notice_no` | 네, 그럼 여기 있을게요. |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f36 | 대화 장면 | `first_down` | 앗, 얘 멈췄어요! |
|  | 온보딩 (중) | `notice_unavailable` | 어라, 알림이 안 켜져요. |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f41 | 대화 장면(예비) | `unlock_battery` | 앗, 배터리 얼마 없어요! |
|  | 온보딩 (좌) | `notice_battery` | 참, 밀면 배터리가 닳아요. |
|  | 온보딩 (중) | `notice_offer` | 배터리 다 차면 부를까요? |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `updateNoticeCover()` |  |
| f43 | 대화 장면(예비) | `unlock_dnd` | 방해 금지! 쉿. |
|  | 대화 장면 | `event_start` | 이벤트 시작했어요! |
| f44 | 대화 장면(예비) | `world_team` |  |
|  | 대화 장면(예비) | `unlock_interrupt_block` | 이제 방해 알림 덜 와요! |
|  | 대화 장면 | `first_reset` | 파일 꼭 안고 있었어요! |
| f45 | 대화 장면(예비) | `tutorial_offline` | 꺼 둬도 포인트는 모여요. |
| f51 | 대화 장면 | `season_start` | 새 꾸미기 들어왔어요! |
| f52 | 대화 장면(예비) | `unlock_reset` | 공장 초기화가 열렸어요! |
|  | 대화 장면 | `reset_intro` | 이게 공장 초기화예요. |

## SD 스티커

| 그림 | 어디서 | 키 | 대사 |
|---|---|---|---|
| a01 | — | `안 씀` |  |
| a02 | 플레이 중 | `renderQuickHelp()` |  |
|  | 플레이 중 | `pointAt()` |  |
| a03 | 플레이 중 | `offerResumeGoal()` |  |
|  | 플레이 중 | `pointAt()` |  |
|  | 플레이 중 | `growTick()` |  |
| a04 | 플레이 중 | `()` |  |
|  | 플레이 중 | `lane_hit` | 맞혔어요! 이제 와르르 와요! |
|  | 플레이 중 | `requeueNotice()` |  |
|  | 플레이 중 | `learn()` |  |
|  | 플레이 중 | `goal_done` | 다 채웠어요! 배터리 받았어요! |
|  | 플레이 중 | `rowSay()` |  |
| a05 | 온보딩 스티커 | `swipe` | 반짝이는 줄을 옆으로 쓱! |
|  | 로딩 화면 | `swipe` | 알림 줄을 옆으로 밀어 정리해요. |
| a07 | 기능 열림 한마디 | `unlock_growth` | 새 목표 생겼어요! |
|  | 플레이 중 | `fever, buy` | 피버다! 막 밀어요! |
| a08 | 기능 열림 한마디 | `unlock_missions` | 오늘 미션 하나 끝! |
|  | 플레이 중 | `renderQuickHelp()` |  |
| a09 | 플레이 중 | `requeueNotice()` |  |
|  | 플레이 중 | `fever, buy` | 피버다! 막 밀어요! |
| a10 | 로딩 화면 | `synergy` | 같은 카테고리 앱을 넣으면 시너지가 생겨요. |
| a11 | 플레이 중 | `miruSay()` |  |
| b01 | 온보딩 스티커 | `pop_reaction` | 줄줄이 터지면 더 벌어요. |
|  | 로딩 화면 | `match` | 같은 앱 알림이 맞닿으면 연쇄가 이어져요. |
|  | 플레이 중 | `c9, c6, c4` | 히익, 폰 안 깨졌죠? |
|  | 플레이 중 | `bondHello()` |  |
| b02 | 온보딩 스티커 | `praise` | 방금 소리 들었어요? 펑! |
|  | 플레이 중 | `reset_done, sync_done` | 파일 챙겼어요! 이번엔 더 빨리 가요! |
|  | 플레이 중 | `bondHello()` |  |
|  | 플레이 중 | `lvRun()` |  |
| b03 | 플레이 중 | `c9, c6, c4` | 히익, 폰 안 깨졌죠? |
|  | 플레이 중 | `buy` | 새 앱 이사 왔어요! |
| b04 | 기능 열림 한마디 | `unlock_synergy` | 비슷한 앱끼리 모아 봐요! |
|  | 로딩 화면 | `fever` | 번개가 꽉 차면 눌러서 피버를 켜요. |
|  | 플레이 중 | `up_all` | 한꺼번에 다 올렸어요! |
|  | 플레이 중 | `runFrom()` |  |
|  | 플레이 중 | `bondHello()` |  |
| b06 | 플레이 중 | `c9, c6, c4` | 히익, 폰 안 깨졌죠? |
|  | 플레이 중 | `requeueNotice()` |  |
|  | 플레이 중 | `bondHello()` |  |
| b08 | 기능 열림 한마디 | `unlock_daily_challenge` | 도전은 매일 새로 와요. |
|  | 플레이 중 | `crash` | 살아났어요! |
|  | 플레이 중 | `contestInvite()` |  |
|  | 플레이 중 | `bondHello()` |  |
| b09 | 기능 열림 한마디 | `unlock_achievements` | 칭호 생겼어요! 불러 드려요? |
|  | 온보딩 스티커 | `first_level` | 벌써 레벨 올랐어요! |
|  | 로딩 화면 | `daily_challenge` | 일일 도전은 본편 배터리를 쓰지 않아요. |
|  | 플레이 중 | `reset_done, sync_done` | 파일 챙겼어요! 이번엔 더 빨리 가요! |
|  | 플레이 중 | `contestInvite()` |  |
|  | 플레이 중 | `endChallenge()` |  |
|  | 플레이 중 | `updateNoticeCover()` |  |
| b10 | — | `안 씀` |  |
| b10p | — | `안 씀` |  |
| b11 | 로딩 화면 | `fever_energy` | 피버 중에는 밀어도 배터리가 줄지 않아요. |
| c03 | 기능 열림 한마디 | `unlock_battery` | 앗, 배터리 얼마 없어요! |
| c04 | 기능 열림 한마디 | `unlock_power_bank` | 보조배터리다! 든든해요. |
|  | 온보딩 스티커 | `notice_battery` | 참, 밀면 배터리가 닳아요. |
|  | 로딩 화면 | `charge` | 밀기를 쉬는 동안 배터리가 다시 차요. |
|  | 플레이 중 | `updateNoticeCover()` |  |
|  | 플레이 중 | `mem_empty_tap` | 아직이에요, 충전 중! |
| c06 | 기능 열림 한마디 | `unlock_spam_filter` | 스팸, 딱 걸렸어요. |
|  | 로딩 화면 | `spam` | 스팸 알림이 끼면 이어지던 연쇄가 끊겨요. |
|  | 플레이 중 | `spam_block` | 뚝! 끊어 버렸어요. |
|  | 플레이 중 | `runFrom()` |  |
|  | 플레이 중 | `requeueNotice()` |  |
|  | 플레이 중 | `rowSay()` |  |
| c07 | 플레이 중 | `spam_call` | 으, 스팸이었어요... |
| c08 | 플레이 중 | `crash` | 살아났어요! |
| c10 | 플레이 중 | `endPointer()` |  |
|  | 플레이 중 | `fever_end` | 휴, 제 팔이 다 아파요. |
| c11 | 기능 열림 한마디 | `unlock_interrupt_block` | 이제 방해 알림 덜 와요! |
|  | 플레이 중 | `tapTile()` |  |
|  | 플레이 중 | `tapTile()` |  |
|  | 플레이 중 | `tapTile()` |  |
| c12 | — | `안 씀` |  |
| d01 | 도크 버튼 안내 | `inbox` | 받기 |
|  | 플레이 중 | `reward` | 선물 뜯었어요! |
| d02 | 온보딩 스티커 | `points` | 터뜨리면 포인트가 들어와요. |
|  | 로딩 화면 | `return` | 자리를 비웠다가 돌아오면 수입을 정산해요. |
| d04 | 플레이 중 | `buy` | 새 앱 이사 왔어요! |
|  | 플레이 중 | `renderQuickHelp()` |  |
|  | 플레이 중 | `renderQuickHelp()` |  |
| d11 | 기능 열림 한마디 | `unlock_game_apps` | 게임 앱까지 왔어요! |
|  | 기능 열림 한마디 | `unlock_cosmetics` | 조각 모아서 꾸며 봐요! |
|  | 플레이 중 | `offerResumeGoal()` |  |
|  | 플레이 중 | `cancelNextPointer()` |  |
| d12 | — | `안 씀` |  |
| g01 | — | `안 씀` |  |
| g02 | — | `안 씀` |  |
| g04 | 도크 버튼 안내 | `up` |  |
|  | 플레이 중 | `cancelNextPointer()` |  |
|  | 플레이 중 | `cancelNextPointer()` |  |
| g05 | 기능 열림 한마디 | `unlock_reset` | 공장 초기화가 열렸어요! |
|  | 로딩 화면 | `factory_reset` | 공장 초기화로 받은 백업 파일은 다음 판에 써요. |
| g06 | 기능 열림 한마디 | `unlock_cloud` | 이제 동기화할 수 있어요! |
| g07 | 기능 열림 한마디 | `unlock_deck` | 쓸 앱만 덱에 넣어요. |
|  | 도크 버튼 안내 | `deck` | 덱 |
|  | 로딩 화면 | `event_cards` | 덱에 끼운 이벤트 카드가 판에 나타나요. |
|  | 플레이 중 | `requeueNotice()` |  |
| g09 | 기능 열림 한마디 | `unlock_book` | 도감에 적어 뒀어요! |
|  | 온보딩 스티커 | `first_unlock` | 뭐가 열렸어요! 볼까요? |
|  | 로딩 화면 | `deck` | 덱에 장착한 앱에서 알림이 와요. |
|  | 플레이 중 | `shop_done` | 우와, 상점 다 털었어요! |
|  | 플레이 중 | `renderInbox()` |  |
|  | 플레이 중 | `updateNoticeCover()` |  |
| g10 | — | `안 씀` |  |
| g11 | 플레이 중 | `mrestTick()` |  |
| g12 | 플레이 중 | `mrestTick()` |  |
| h01 | 플레이 중 | `renderQuickHelp()` |  |
| h02 | 플레이 중 | `miruPoke()` |  |
| h03 | 플레이 중 | `lottoReels()` |  |
| i01 | 온보딩 스티커 | `high_five` | 손 주세요, 하이파이브! |
|  | 플레이 중 | `renderAttend()` |  |
| i02 | 플레이 중 | `onbHighFive()` |  |
| i03 | 플레이 중 | `renderAttend()` |  |
|  | 플레이 중 | `miruPoke()` |  |
|  | 플레이 중 | `pat` | 헤헤, 머리 쓰담이다. |
|  | 플레이 중 | `renderAlbum()` |  |
| i04 | 플레이 중 | `miruPoke()` |  |
| i05 | 플레이 중 | `mem_idle_long` | 저기요, 자요? |
| i06 | 플레이 중 | `mem_idle_long` | 저기요, 자요? |
|  | 플레이 중 | `runFrom()` |  |
| i07 | 기능 열림 한마디 | `purchase_thanks` | 고마워요, 진짜로요! |
|  | 플레이 중 | `offerResumeGoal()` |  |
|  | 플레이 중 | `fever, buy` | 피버다! 막 밀어요! |
| i08 | 플레이 중 | `bootAcct()` |  |
|  | 플레이 중 | `mem_long_away, return` | 왜 이제 왔어요! |
|  | 플레이 중 | `miruPoke()` |  |
|  | 플레이 중 | `dareSkip()` |  |
|  | 플레이 중 | `purchase_thanks` | 고마워요, 진짜로요! |
| j02 | 플레이 중 | `refreshGoal()` |  |
|  | 플레이 중 | `best` | 잠깐, 이거 신기록이에요! |
| j03 | 플레이 중 | `renderChal()` |  |
| j04 | 플레이 중 | `renderChal()` |  |
|  | 플레이 중 | `leaguePop()` |  |
|  | 플레이 중 | `renderContest()` |  |
|  | 플레이 중 | `contestInvite()` |  |
|  | 플레이 중 | `ladder()` |  |
|  | 플레이 중 | `weekCard()` |  |
|  | 플레이 중 | `endChallenge()` |  |
| j05 | 플레이 중 | `renderBook()` |  |
| j06 | 플레이 중 | `renderQuickHelp()` |  |
| j07 | 플레이 중 | `level, wallet` | 레벨 올랐어요! |
|  | 플레이 중 | `mem_long_away, return` | 왜 이제 왔어요! |
|  | 플레이 중 | `renderQuickHelp()` |  |
| j08 | 도크 버튼 안내 | `menu` |  |
| k01 | 플레이 중 | `renderInbox()` |  |
| k02 | 플레이 중 | `activateSpeedVisual()` |  |
| k03 | 플레이 중 | `starReceiptShow()` |  |
|  | 플레이 중 | `offerDouble()` |  |
|  | 플레이 중 | `leaguePop()` |  |
|  | 플레이 중 | `contestInvite()` |  |
| k04 | 플레이 중 | `growthGain()` |  |
| k05 | 플레이 중 | `renderQuickHelp()` |  |
|  | 플레이 중 | `afterVisual()` |  |
| k06 | 플레이 중 | `growthGain()` |  |
|  | 플레이 중 | `reward` | 선물 뜯었어요! |
| n01 | 플레이 중 | `updateBuffs()` |  |
|  | 플레이 중 | `dareTryOffer()` |  |
|  | 플레이 중 | `dareSkip()` |  |
| n02 | 플레이 중 | `play()` |  |
|  | 플레이 중 | `contestInvite()` |  |
|  | 플레이 중 | `dareWinLine()` |  |
| n03 | 플레이 중 | `dareAfter()` |  |
| n04 | 플레이 중 | `rivalNews()` |  |
|  | 플레이 중 | `bondHello()` |  |
| n05 | 플레이 중 | `bondLevelLine()` |  |
|  | 플레이 중 | `bondGive()` |  |
|  | 플레이 중 | `renderAlbum()` |  |
| n06 | 플레이 중 | `bondHello()` |  |
|  | 플레이 중 | `bondHello()` |  |
| n07 | 플레이 중 | `bondLevelLine()` |  |
|  | 플레이 중 | `bondGive()` |  |
|  | 플레이 중 | `renderAlbum()` |  |
| n08 | 플레이 중 | `bondLevelLine()` |  |
|  | 플레이 중 | `bondGive()` |  |
|  | 플레이 중 | `renderAlbum()` |  |
| o01 | 온보딩 스티커 | `alert_rain` | 앗, 잠깐만요, 너무 많아요! |
| o02 | 온보딩 스티커 | `pop` | 같은 앱끼리 붙이면 펑! |
| p01 | 플레이 중 | `feverTick()` |  |
|  | 플레이 중 | `fever` | 피버다! 막 밀어요! |
|  | 플레이 중 | `feverSay()` |  |
|  | 플레이 중 | `fever, buy` | 피버다! 막 밀어요! |
| p02 | 도크 버튼 안내 | `shop` |  |
|  | 플레이 중 | `renderCos()` |  |
|  | 플레이 중 | `fever, buy` | 피버다! 막 밀어요! |
| q01 | — | `안 씀` |  |
| q02 | — | `안 씀` |  |
| q03 | — | `안 씀` |  |
| q04 | — | `안 씀` |  |
| q05 | — | `안 씀` |  |

앱에 있지만 아무 데서도 안 쓰는 SD: a01, b10, b10p, c12, d12, g01, g02, g10, q01, q02, q03, q04, q05
코드가 부르는데 파일이 없는 그림: 없음
