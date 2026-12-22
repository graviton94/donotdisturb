# 화면 세션 상태 기록 (최신이 위)

> 주도 세션 요청은 이제 docs/status/lead-queue.md 한 곳에 모으고, 사용자가 달라고 할 때 한 번에 전달함. 아래 옛 항목의 "주도 세션 요청"도 거기로 옮김.



## 12/22 화면 · 버그 타임 첫 소개, 고성급 덱 켬, 상점·강화·메뉴 개선 (사용자 승인)

- 고성급 덱: 기본으로 켬(사용자 승인 12/22). 끄고 비교하려면 `?hsd=0`.
- 버그 타임 첫 소개 카드: 시작 1턴 전(`startsInSwipes === 1`)에 한 번만 뜸. 카드가 떠 있는 동안 30초가 흐르지 않음. 저장 키 `learn-bugintro`.
- 버그 타임 중: 미루의 다른 대사는 끝날 때까지 기다림. 연쇄 글자는 점수판 아래로 옮겨 타이머를 가리지 않음. 끝나면 "복구 완료!"와 그동안 번 P, 잡은 버그 수를 보여 줌(화면에서 더한 값, 규칙 변경 없음).
- 버그 수정: `resetAdvice.expectedSpeedupPermille`이 있으면 초기화 화면이 열리지 않던 오류(없는 아이콘 이름). build.py가 없는 아이콘 이름을 막음.
- 버그 수정: 강화할 때마다 목록 전체가 비었다가 다시 나타나던 것, 첫 강화 뒤 목록이 위로 밀리던 것.
- 상점: 다음 앱을 맨 위 큰 카드로, 보유한 앱은 맨 아래 아이콘 칸으로. 살 수 있는 버튼은 초록, 화면의 가장 큰 행동은 금색(상점·강화·★·초기화·백업 공통).
- 메뉴: 선 아이콘을 게임 아이콘으로 바꾸고 글자를 왼쪽으로 맞춤. 쓴 P는 지갑에서, 오른 레벨은 버튼에서 뜸.
- 검수: growthtest, growthtest2, leadtest(일반·동작 줄이기), cttest, vntest, onbtest, pacetest, dndtest 통과. 그 뒤 초기화·백업 버튼 색만 바꿨고 화면으로 확인함. leadtest는 중간에 한 번 업적 보상 확인 창을 기다리다 실패했고, 다시 돌린 두 번은 통과(원인 미확인). paneltest는 옛 메뉴를 찾는 테스트라 지금 화면과 맞지 않음. 실기기 확인은 하지 않음.
- 그림: docs/design/mockups/screen-1222.png

## 12/22 화면 · 점수판 정리 + 미루 한마디 유실 수정 (aeabdf45 다음)

- 점수판: 점수 숫자만 정중앙에 두고 배율은 오른쪽에 붙임(사용자 지시). 전에는 둘을 합쳐 가운데로 맞춰 점수가 왼쪽으로 밀렸음.
- 점수판 아래 글자(적중, 시너지, 목표 추가, 두 수 성공, 노트 성공)는 한 줄씩 자리를 잡음(최대 3줄). 전에는 같은 자리에 겹치고 떠오르며 점수를 가렸음. 왼쪽 위에 한 번 더 뜨던 "적중!"은 뺌.
- 버그 수정: 미루의 처음 안내가 밀려 있으면 해금 한마디(sd)가 10초 뒤 버려지던 문제. 미루가 말하는 동안은 차례를 기다림(최대 45초).
- dndtest: 버그 타임 동안 배터리가 줄지 않는 규칙과 드문 단서에 맞춰 고침. 앞 절에 적은 실패는 이 때문이었고 게임 버그가 아니었음. vntest는 장면이 열릴 때까지 기다리게 함.
- 검수: growthtest, growthtest2, leadtest(일반·동작 줄이기), cttest, vntest(6회), onbtest, pacetest, dndtest 모두 통과. 실기기 확인은 하지 않음.

## 12/22 화면 · 미루 말투 전수 점검 + 정보 카드 (사용자 지시, 97cd59fd 다음)

- 원인: 처음 안내 `learn()`에 미루 대사가 없는 항목이 있으면 시스템 설명문이 미루 말풍선에 그대로 나갔음(두 수 설계, 패턴 노트, 예고 사냥, 스팸 러시, 일반 버그 타임). 다섯 항목에 미루 대사를 만들고, 대사가 없으면 말풍선 대신 안내 카드로만 나가게 막음.
- 숫자·조건을 말하던 대사도 고침: 줄 누르기, 번개, 방해 금지, 도전 안내, 패스 데이터, 미션 완료, 친밀도, 복귀 목표.
- 숫자 설명은 정보 카드로 옮김. 떠다니던 흰 알약(`#progress-notice`)을 없애고, 누른 곳 바로 옆에 꼬리가 붙는 남색 카드로 바꿈(제목, 값, 설명 한 줄, 보상은 금색 한 줄). 미래시 띠를 가리지 않으며 다음 터치에 닫힘. 줄·번개·미래시·목표·스팸 과열·버그 타임·방해 금지가 같은 모양. docs/design/mockups/info-card.png.
- 버그 수정: 다음 행동 갱신(`updateNextAction`)이 등장 중(0.5초)인 미루를 도로 숨겨 대사가 가끔 사라지던 문제.
- 코어 변경·요청 없음.
- 검수: growthtest, growthtest2, leadtest(일반·동작 줄이기), cttest, vntest, onbtest, pacetest 통과. dndtest는 실패하지만 수정 전 화면(97cd59fd)도 같은 줄(판 읽기 단서 `cue`가 null)에서 같은 오류로 멈춤. 이번 수정과 무관, 원인은 아직 안 봄. 실기기 확인은 하지 않음.

## 12/22 화면 · 발주 X·q01 반영 + 미리보기 문구 보완 (38a56877 기준)

- 38a56877까지 병합, 코어 재빌드. 주도 검토 문구 두 건 보완(스팸 문자를 터뜨릴 때만 환급 가능 / 미래시 적중과 목표 충족이 함께 필요).
- 받은 9장을 `tools/commissions/import_x.py`로 자름(바깥 마젠타만 제거해 보라색 그림은 불투명 유지). ui/set, ui/deckup, ui/fx, ui/mascot q01~q05.
- `?hsd` 미리보기(기본 화면은 그대로, 승인 대기): 세트 아이콘, ★3·4·5 카드 테두리, 별 5칸, 세트 발동 캡슐과 세트별 빛, 2단계 첫 완성 장면(세트마다 한 번), 미루 q02·q04·q05.
- 개발판 변이: 육각 배지 그림, 두 가닥·육각 파동 빛, 첫 연결 때 q03 한 번.
- 버그 타임 첫 소개 카드: q01로 시안 갱신(docs/design/mockups/bugtime-intro.png). 게임 코드에는 아직 없음, 승인 대기.
- 잘라 두고 아직 안 쓴 것: 강화권 2종, 변이 대표, 세트 조합·완성 표시·빈 자리, 대표 세트 판, 부족한 별 칩, 연결선, 단계 보석, 모서리 빛, 다음 별, 채워진 별(기존 금색 별 사용), 별 박힘 빛.
- 미래시 띠·점수판 배경(기본 화면, 사용자 요청): 밋밋한 흰 판 → 점무늬와 빗금 빛이 있는 남색 전광판. 점수 집계 때는 같은 판이 방사형 빛의 점수판으로 바뀌고 1~2연쇄 파랑, 3~5 주황, 6 이상 금·빨강. 정지 배경이고 투명도만 움직임. 버그 타임 보라 배경은 유지. docs/design/mockups/lane-score-bg.png.
- 검수: growthtest, growthtest2, leadtest(일반·동작 줄이기), cttest. q04·q05와 덱을 바꿔 세트가 완성되는 실제 흐름은 따로 재현하지 않음(장면은 직접 호출로 확인). 실기기와 프레임 측정 안 함.

## 12/22 화면 · 변이 A안 확정 + 고성급 덱 미리보기 + 발주 X (b530505f 기준)

- b530505f까지 병합하고 코어 재빌드. 임시 표 ML_CAT을 빼고 `mutationTrial`(진행 중) → `prestigeExchange.mutation`(active) 순서로 category를 읽음. 시안 B·C와 `?mlv`는 삭제. `mutationLinks`가 있을 때만 보이는 조건은 그대로.
- 고성급 덱 제안은 사용자 승인 전이라 기본 화면에 넣지 않음. 개발 서버에서 `?hsd`를 붙이면 보임(앱에서는 켜지지 않음). 시안: docs/design/mockups/high-star-deck.png (왼쪽부터 지금 / 방어 1단계 / 연쇄 2단계 / 판에서 발동).
  - 덱 화면: 대표 세트 이름·단계·한 줄 효과(setPlay), 다음 목표의 앱별 부족분(setProgress.missing), 덱 카드의 별과 ★5 테두리(deckApps.stars).
  - 판: setFired에 온 세트만, effectSources에 실제 결과가 있을 때 세트 색 캡슐 1개. 같은 세트의 기존 글자 팝은 숨겨 두 번 나오지 않음. 결과가 없으면 아무것도 띄우지 않음.
  - 회신 의견대로 판의 별 점과 ★5 왕관은 뺌.
- 정정: 지난번에 앱별 부족한 별 수가 화면에 없다고 적었는데, 가장 가까운 세트 하나는 `nearStarSet` 카드가 이미 ★현재→목표로 보여 주고 있었음.
- 알려진 점: 캡슐은 0.45초 뒤에 뜨므로 그 전에 다음 줄을 밀면 기존 팝과 똑같이 생략됨.
- relayPair 픽스처: 4번 밀기 → setFired 2개, extraDrops 2 확인. 요청대로 새 표시는 넣지 않음.
- 발주 X: 아이콘 12, 덱 부품 12, FX 8, SD 4장, 큰 일러스트 1장. docs/design/commission-x-set-mutation.md, commissions.json, 발주 보드에 같은 내용. 보드의 V는 "받음 · 보류"로 고침.
- 검수: growthtest, growthtest2, leadtest(일반·동작 줄이기), cttest 통과. 실기기 확인과 프레임 측정은 안 함.

## 12/22 화면 · 변이 연결 시안 + 고성급 덱 점검 (6fb48e40 기준)

**과제 1 · 변이 연결 (개발판 전용)**
- 6fb48e40까지 병합, 코어 재빌드. `--growth-v1 --mutation-links` 서버에서 linkMedia·linkDaily 확인: 3번을 밀면 4→2 합체, 2번 폭발, 응답에 `mutationLink`가 옴. 기존 화면에는 다른 앱끼리 왜 합쳐졌는지 보여 주는 표시가 없었음.
- 시안 3종을 실제 게임 코드에 넣음. `snapshot.mutationLinks` 배열이 있을 때만 켜져서 기본판·기본 성장판에는 안 보임(필드 없음 확인). 비교는 `?mlv=a|b|c`.
  - A 육각 배지(추천): 변이 앱 아이콘 오른쪽 아래에 보라 육각 + 추가 분류 그림(미디어 ▶ / 생활 해). 연결 기회가 판에 있으면 배지만 살짝 숨 쉬고, 어느 줄을 밀지는 알려 주지 않음.
  - B 카드 왼쪽 보라 띠 + 이름 옆 "+미디어" 태그. 읽기는 쉽지만 카드가 시끄러워지고 정답 힌트처럼 보임.
  - C 기회가 있을 때만 아이콘 후광. 평소에는 아무 표시가 없어서 변이 앱을 가졌다는 성취감이 약함.
- 합체 순간(A·B·C 공통): 들어오는 카드에서 남는 아이콘까지 보라·하늘 두 가닥(0~150ms), 60ms부터 남는 아이콘 자리에 보라 육각 고리가 퍼짐(520ms까지, 해당 줄이 터져도 그 자리에 고정), "미디어 연결!"/"생활 연결!" 팝. 주황 마름모·미래시 고리·일반 힌트와 모양·색이 겹치지 않음. reduce에서는 가닥 없이 고리만. 지급·판정·힌트는 그대로.
- 색: 보라 #8B5CF6 → 하늘 #3EE0FF. 새 에셋 발주 없음(모두 코드로 그림).
- 시안: docs/design/mockups/mutation-link.png (위: A/B/C 정지 화면, 아래: A 합체 순간을 실제 판에서 10배 느리게 촬영).

**과제 2 · 고성급 덱 점검 (cascadePlay·set 픽스처, 덱/별 강화/세트 화면)**
1. 덱 전략이 한눈에 보이나? → 약함. 세트 이름과 단계는 덱 화면 아래쪽 작은 칩("연쇄 2단계 · 폭발 가치 +75%")에만 있고, 덱 파워 카드에는 숫자만 있음.
2. 다음 세트까지 어떤 앱의 별이 몇 개 부족한가? → 반만 됨. setProgress로 빠진 앱은 알 수 있지만, 앱별로 별이 몇 개 필요한지는 계약에 없음.
3. 세트를 완성하면 판에서 뭐가 바뀌나? → setPlay 표시(#134)로 일부만 됨. 덱 화면에는 "판에서 이렇게 달라져요" 같은 한 줄 설명이 없음.
4. 고성급 앱이 일반 앱보다 귀하고 완성돼 보이나? → 약함. 별은 별 강화 화면에만 있음. 덱 카드는 Lv만, 판의 줄은 일반 앱과 똑같음.
5. 세트 효과가 터질 때 보상감이 있나? → 효과 캡슐은 있지만 세트마다 고유한 색이나 연출은 없음.
- 화면 제안(규칙·수치 변경 없음, 승인 후 구현):
  - 덱 파워 카드 안에 대표 세트 이름·단계와 한 줄 효과.
  - 덱 카드에 ★ 단계 테두리(★5는 홀로 테두리와 왕관).
  - 판의 줄 아이콘에 ★3 이상이면 작은 별 점.
  - 세트 계획 칸에 "쥐메일 ★2 더" 같은 앱별 남은 별 수.
  - 세트 효과가 터질 때 세트 색으로 나오는 효과 캡슐.
- 필요한 필드는 lead-queue.md 「12/22 화면 · 고성급 덱 표시 필드」에 적음.

**검증**: growthtest·growthtest2 전부 통과, leadtest 일반·reduce 통과, cttest 통과(새 서버). 변이 시안 촬영 중 페이지 오류 0.

## 12/21 화면 · f8f6a1b2 회신 (두 수 마름모 유지 시간)

- f8f6a1b2 병합. 완성 마름모: 착지(merged +85ms)부터 표시, 갈라짐 시작 = max(착지+120ms, 해당 into.id burst 시각), 80ms 흩어짐 후 소멸.
- 첫 폭발 시점·impact-flash·빛 두 갈래는 burst 순간 그대로. 히트스톱·입력 잠금·소리·진동 추가 없음.
- 그리는 층: 빛 층(drawLights) 다음, 팝 아래. 일반 합성(흰 중심 + 주황 면). burst 뒤에는 그 좌표에 고정(새 줄 안 따라감).
- 확인(실제 속도, 360): planRelay(날씨 동시 폭발)·plan(시계 단독) 모두 폭발 빛 위에 완성 마름모가 약 120ms 보임. 시안 docs/design/mockups/two-move-hold.png, two-move-real.mp4, two-move-real-solo.mp4.
- 검사: growthtest·growthtest2·leadtest(일반·reduce)·cttest 통과. cttest는 leadtest 직후 같은 서버에서 돌리면 "no level_up"으로 실패하고, 서버를 새로 띄우면 통과(이전 회차와 같은 현상).

## 12/20 화면 · e225fddd 회신 (두 수 마름모 시안) + 버그 타임 소개 시안 v2

- e225fddd 병합. §1~3 시안을 실제 화면에 넣음 (UI 24 프레임·왼쪽 레일·점·노드 끔, ui/plan 파일은 보관).
  - 판: 두 앱 아이콘 안쪽 모서리에 주황 마름모 반쪽(14×7, 360 기준). ready 진입 때 3px 당김(180ms). 가운데 줄을 끄는 만큼 최대 5px 가까워지고 밝아짐. 원래 줄·글자는 그대로.
  - 반쪽은 각 줄의 그리기 변환 안에서 그려 연쇄 중 카메라·찌그러짐을 따라감. 밀고 나서도 실제 줄을 타고 내려와 합체 자리에서 만남.
  - 성공: merged(from·into가 밀기 직전 matchIds)일 때만 착지 시점(85ms)에 흰 중심 마름모, 그 줄의 burst에서 좌우로 갈라짐 + impact-flash + 빛 두 갈래. 왼쪽 레일 파열·성공 때 녹색 링/crackle 끔. 성공 팝·레벨업 대기 규칙 그대로.
  - 띠: possible = sourceSlot 아이콘 하단 안쪽 12px 갈라진 마름모(틈 2px), ready = 첫 칸 틈 1px. 링·눈금·점멸 없음.
  - 동작 줄이기: 정지 반쪽과 성공 글자만.
- 시안: docs/design/mockups/two-move-diamond.png (기존 UI 24 | ready 정지 | 밀기 중 | 합체(느리게) | 갈라짐(느리게)), two-move-real.mp4, two-move-slow.mp4(합체 구간 0.12배속), two-move-diamond-reduce.png.
- 관찰: planRelay에서는 합체→첫 폭발이 약 50ms라, 실제 속도에서는 완성 마름모가 거의 보이지 않고 날씨 줄 폭발 빛에 묻힘.
- 버그 타임 첫 소개 카드 시안 v2(글리치·오염, 피버 카드와 같은 틀에 테마 반대): docs/design/mockups/bugtime-intro.png. SD q01 재발주(보드 카드 W). 카드는 아직 코드에 넣지 않음.
- 검사: growthtest·growthtest2·leadtest(일반·reduce)·cttest 통과.

## 12/20 주도 b366ce37 회신 두 건 (성공 팝·레벨업 카드 / 버그 타임 표식 슬롯)

- 1 성공 팝: laneResult는 planBonusPermille>0 응답당 팝 하나만 보관하고, 그 수의 연출이 끝난 첫 프레임에 결정한다. 전용 큰 카드가 바로 열릴 조건(lvPend·lvBig·paceOk)이면 카드가 닫히고 판이 돌아온 뒤 한 번, 작은 배너·간격 대기면 즉시. 먼저 표시했다면 큰 카드만 팝 종료(1.5초)까지 대기. 다음 응답·도전 진입·초기화/동기화에서 버림, 재실행엔 저장 안 함. 소리·진동은 표시할 때 한 번. 동작 줄이기는 텍스트만.
  - plan 2→3: 카드 열림(1.8~2.4초) 중 0회 → 닫은 직후 1회. planStage: 카드 없음, 1.6초에 1회.
- 2 버그 타임 표식: 슬롯을 세지 않는 경계 번개(18px, 두 아이콘 사이)로 바꾸고, 남은 수는 띠 아래 보라 알약("버그 타임 N수 뒤" / "Bug Time in N"). 패턴 노트 묶음 안이면 묶음 안에 그린다. sourceSlot 보정 없음.
  - planStage: 다섯 아이콘 + 다섯째 고리 + "2수 뒤" → 2번 줄 → 첫 칸 ready + "1수 뒤" → 3번 줄 → pb 750 1회, 버그 타임 시작(activeMs 30000, bonusLeft 5, stageBonus 없음). 한/영 360px, 동작 줄이기 확인.
- 두 수 표시 그림: UI 23(주황)·UI 24(그레이스케일) 받아 적용했으나 사용자 평가가 낮아 체인 연출은 보류, 주도 세션에 아이디어 요청.
- 회귀: i18n·빌드·growthtest 1·2·playtest·onbtest·cttest·leadtest ×2 통과.

## 12/20 후속 §1~4 + 큰 덱 두 수(sourceSlot) + 조각 교환소 리메이크 (ccr-balance-port bbc6b521 병합)

- §1 leadtest: 성장 미션·업적 수령 뒤 `confirmReward`로 확인 → 닫힘을 기다림. 추가로 결과 확인 버튼이 도전 시트를 다시 여는 경쟁을 기다리고, 교환소가 썸네일 → 선택 → 구매 순서인 것에 맞췄음. 일반·동작 줄이기 모두 통과.
- §2 ct gate: `ctGate`는 세션 ID가 비면 바로 반환하고, `anStart`는 game_session_start 직후 gate를 비운 뒤 한 번 다시 판정. 첫 gate는 같은 세션 1건, 같은 상태는 0건, 조건이 바뀌면 1건, 마지막 기록·재시작 모두 확인(4회). cttest 3회 통과.
- §3 두 수: possible은 미래시 `sourceSlot` 칸(1 기준, 없으면 2)에 주황 고리 배지, ready는 첫 칸 + 판의 matchIds 두 줄 점선 테두리·연결선. 보너스 표시는 planBonusPermille > 0일 때만 "두 수 성공 +N%" 1회(기존 맞힘 팝과 겹치지 않음). 스팸 열기로 띠가 3칸일 때 표시 칸이 뒤면 그 칸까지 늘림. 표시 칸은 흐림 없이 보임.
  - plan: 2→3 / 3→2 성공 750, 2→6 해제, 4 단독 보너스 없음, 저장·재개 유지, 일일 도전 미노출.
  - planRelay: 다섯째 칸 표시 → 2번 밀기 → 첫 칸·넷째 칸 game_match, ready → 3번 밀기 → 성공 750 1회, 첫 칸 weather 복귀. 오류 없음.
- §4 setPlay(성장판만): firewall = 스팸 줄 "환급 준비 / N회 뒤 환급" + 환급 팝, ignition = 피버 원 "+N초" 꼬리표 + 점화 팝, relay = 목표 링 "+N" 칩 + "목표 +N칸" 팝, cascade = 띠 아래 "다음 3번째 폭발 +N%"(지갑 증가로 표시하지 않음). 버그 타임은 두 종류 유지.
- 조각 교환소 전면 리메이크: 보유 조각 히어로, 알약 탭, 시즌 남은 시간, 대표 카드(미리 보기·구매), 등급색 타일, 2열 카드(기본·지난 시즌), 타이틀·복장 미리 보기 카드, 빈 화면. 데이터 속성은 그대로라 기존 흐름 동일. 한/영 360~390px 확인.
- 회귀: i18n·빌드, playtest, onbtest, growthtest 1·2, cttest, leadtest ×2 전부 통과. 신규 에셋 발주 없음.

## 12/20 리듬 리뉴얼 5단계 (띠 다듬기 + 주도 526671c 화면 연결·검수)
- 병합: ccr-balance-port 526671c(화면 c9f5d2c2 포함)를 화면 브랜치에 병합. 충돌 없음. core는 `gradle --offline installDist`(core/ 단독)로 재빌드, core-catalog 갱신.
- 띠 아이콘 중심: 전역 `.ic` 규칙의 margin-right 3px가 띠 아이콘을 1.5px 왼쪽으로 밀던 원인 제거. ×10 표는 판정 원 밖 트랙 위 작은 표로 분리(원·아이콘을 가리지 않음). 별 테두리 아이콘(ico stars)이 띠에서 비어 보이던 문제 → 띠는 테두리 없는 아이콘 사용.
- 피버 원: 그라데이션 번개(굵게), 충전 중 칸 오를 때 번개 톡, 80% 이상 흔들림, 준비 = 금색 원 + 바깥 빛 맥동 + 번개 튐 + 가끔 스파크, 진행 = 붉은 원 + 깜빡이는 번개. 캔버스 피버 빛 크기를 띠 원에 맞춤.
- 변칙 판: 시작 순간 화면 가운데 "변칙 판!" + 종류 이름(예고 사냥/스팸 러시) 크게 + 보라 링 + 소리·진동. 진행 중 화면 테두리 보라 맥동(마지막 5초 분홍·빠르게). 헤더 둘째 줄 알약: 번개 + 종류 이름 + 남은 보너스 점 5개(bonusLeft) + 남은 초(5초 이하 빨강 맥동), 반짝임이 지나감. 누르면 종류별 한 줄 설명. 보너스 받은 수는 "+25%" 팝 + 알약 튐. 기기 시계로 0이 되면 접힘을 풀고 "변칙 끝!" 후 snapshot을 새로 읽음.
- 첫 안내: 종류별 처음 한 번 미루 안내(learn). 스팸 러시는 "스팸을 밀면 수입 +25%, 다른 앱도 합쳐져요".
- 판정: state.judge만 읽음(같은 객체면 다시 안 띄움). judge 없는 snapshot은 combo 숫자만 유지. 카운터 칸은 combo≥2면 "N 콤보", 아니면 "N 연속".
- 예고 적중(forecastHit=true): 판정 원에 초록 링 + "적중!"(Board 보너스가 있으면 "적중 +N%"). 
- 패턴 노트: patternNote 칸들을 하늘색 캡슐로 묶고 "+15%" 표시. patternCompleted면 "노트 성공 +15%" 팝 + 소리. 처음 한 번 설명.
- Board: 보조 강화 설명은 byId assist.Board("예고 적중 수입 +5%"), 백업 상점은 이름 "넓은 알림창" + byId backup.Board 설명 줄. i18n assist_Board_d도 같은 뜻으로 교체.
- 띠 칸 맞춤: 들어가지 않는 칸은 통째로 숨김(잘린 노트 없음). 과열 3칸에서도 동일.
- 검수: 개발 서버 --growth-v1 growthFixture hunt·rush(두 번 밀기 후 시작)·note(id 4) 실제 밀기로 확인. rush 중 배터리 소모 없음(8→8), stageBonusPermille 250 두 번 + bonusLeft 5→3 표시. 360×780 한국어·360×640 영어 화면 확인. i18n 검사·빌드·playtest·onbtest·growthtest·growthtest2·cttest 통과. 동작 줄이기에서는 화면 테두리·링·알약 움직임 꺼짐(코드 확인).
- 남은 것: leadtest.js가 획득 팝업(#acquisition)에 클릭이 막혀 시간 초과. 이번 변경 전 빌드(abc0980)로도 같은 실패라 이번 수정과 무관, 병합된 코어 쪽 흐름 변화로 보임. 세트 setPlay(방어 재사용 수·연속 폭발 준비) 표시는 아직 안 함. 실기기·CI 미실행.

## 12/20 리듬 리뉴얼 4단계 (헤더 둘째 줄 + 미래시 띠 전면 재작성)
- 헤더 둘째 줄(B): 첫 줄 바로 아래 8px, 높이 28px 알약으로 통일. 왼쪽 다음 목표 칩 → 사이드 퀘스트 칩 → 오른쪽 끝(배터리 오른쪽 끝에 맞춤) 방해 금지·배속 원 2개(지름 28px). 위치는 화면에서 첫 줄을 재서 정하므로 640 높이 화면에서도 어긋나지 않음.
- 띠: 둘째 줄 아래 10px, 높이를 앱 카드 1줄과 같게. 안쪽은 한 축에 정렬: 판정 원(이번 밀기 앱, ×10 표는 원 오른쪽 아래 안쪽) → 트랙 위 노트(앱 아이콘 가운데 정렬 흰 카드) → 변칙 표시 → 카운터 칸 → 구분선 → 피버 원(번개 + %/"피버!"/남은 초가 원 안에). 막대 밖으로 매달린 표 없음.
- 카운터 칸: 큰 숫자 + 작은 이름 한 칸. 코어 콤보가 오면 "N 콤보"(판정 색), 없으면 "N 연속". 떠다니던 연속 표는 띠가 있을 때 숨김.
- 변칙 판 진행 중: 헤더가 접히고 둘째 줄 자리에 보라 알약 "변칙 판 · N초"가 가운데. 띠 안 글자 끼워넣기 없앰.
- 사이드 퀘스트 "예고 맞히기" 삭제(4종).

## 12/20 리듬 리뉴얼 3단계 (미래시 띠 재설계 · 사이드 퀘스트 · 결과 색)
- 띠를 한 막대로 합침: 왼쪽 판정 원(이번 밀기 앱) → 가는 트랙 위 노트(다음 밀기들) → 구분선 → 오른쪽 피버 원(게이지 고리, 아래 표에 %·"피버!"·남은 초). 모든 표(×10·연속·콤보·피버)는 같은 진한 표로 막대 아래 가장자리에 매달림.
- 연쇄 중: 띠 안 노트·피버가 잠깐 사라지고 같은 유리 막대 위에 숫자 하나 + ×배율. (이전의 까만 배경 없앰)
- 사이드 퀘스트 칩(헤더 둘째 줄): 아이콘이 든 진행 고리 + 짧은 이름 + n/목표 + 배터리. 5종 정의는 lead-queue 31.
- 결과 색: PERFECT 금→분홍, GREAT 하늘→파랑, GOOD 민트→초록(판정 원 테두리도 같은 색으로 번쩍). ×배율 태그는 ×2 미만 흰·파랑, ×5 미만 금, ×10 미만 주황, ×50 미만 빨강·분홍, 그 이상 무지개. 숫자는 연쇄 단계 색(STAGE_COL)을 따름.

## 12/20 리듬 리뉴얼 2단계 (화면 B·C + 점수 표시)
- B(띠가 켜졌을 때): 원형 버튼 줄 없앰. 피버는 띠 아래 게이지 + 가득 차면 띠 전체가 빛나고 눌러서 시작. 받기는 아래 메뉴 "보상"으로. 방해 금지·배속은 배터리 아래 작은 아이콘 2개, 다음 목표는 Lv 아래 작은 칩. 헤더 데이터 칸 숨김. 판은 띠 바로 아래부터 시작해 10줄이 더 크게 들어감.
- 점수: 파랑×빨강 캡슐을 없애고 큰 숫자 하나(점수×배율 실시간) + 옆에 작은 기울어진 ×배율. 띠 위에서 셈. 총합 화면의 "a × b" 식도 ×배율 태그만.
- 2차 다듬기: 피버는 띠 오른쪽 번개 버튼(게이지가 버튼 배경으로 차오름, 다 차면 금색으로 빛남). 판 목표는 이름을 붙여 헤더 둘째 줄로("터뜨린 밀기 3/22" + 배터리 표시). 둘째 줄은 다음 목표 → 판 목표(또는 미루 도전) → 작은 아이콘 순서로 겹치지 않게 흐름. ×10·연속·콤보 표는 같은 진한 표로 통일. 연쇄 중에는 띠가 어두운 계산판이 됨.
- C: `specialStage.activeMs > 0`이면 Lv·목표·작은 아이콘·아래 메뉴 접힘, "▲ 메뉴" 손잡이로 5초 펼침.
- 판정·콤보 자리: `judge`가 오면 첫 칸 위에 판정 글자, 띠 위에 "N 콤보"(연속 칩 대신). 값이 없으면 아무것도 안 보임.
- 띠가 없을 때(초반·도전)는 기존 원형 버튼 줄 그대로, 점수는 같은 숫자 하나 방식.
- 검사: 360×780 ko, 360×640 en 오류 없음, playtest·onbtest 통과.

## 12/20 리듬 리뉴얼 1단계 (화면, `0d493d2`)
- 상단 원형 버튼 4→5칸. 5번째는 다음 목표(전 `#stage-goal` 캡슐) 타일: 앱 아이콘 + 진행 링 + 라벨(구매/%/Lv). 캡슐 줄을 없애 그 높이를 판에 돌렸다. 영어 방해 금지 라벨은 `tile_dnd`("DND").
- 미래시 띠: 타일 라벨 바로 아래. nextRefill을 왼쪽부터 최대 5칸(첫 칸 금색 ×refillMatchCount), 오른쪽 끝 판 목표 링(n/target). 도전 미루 칩은 링 자리, 연속 칩은 링 왼쪽으로 옮겼다(과열 중에는 연속 칩 숨김).
- `specialStage` {startsInSwipes, activeMs}가 오면 보라 "변칙" 표지·진행 띠를 그린다(lead-queue 29, 아직 코어 없음). QA: `__lane({specialStage:{startsInSwipes:2}})`.
- 밀 때 첫 보충이 띠 첫 칸에서 판 맨 위로 떨어지는 연출, 한 밀기마다 띠가 한 칸 흘러오는 연출.
- 연쇄 2번째 폭발부터 BGM 박자 격자(메인 104bpm 반박, 피버 190bpm)에 맞춰 시작 시각만 당기거나 미룬다(최대 40ms 앞당김). 도전 판 제외, 음악 꺼짐이면 그대로. 띠 첫 칸이 박자에 맞춰 숨 쉰다(모션 줄이기 시 끔).
- 확인: 360×780 ko, 360×640 en, playtest 8회 no errors, onbtest 통과. 미검증: 실기기 소리 지연 체감.
- 코어 요청: lead-queue 25~30.

## 12/18 인계 회신 (기준 e55a14e, 코어 03ae5fc5) — 화면 세션

커밋 (모두 ccr-9efafd3c-bh5fdz, [skip ci]): bbfdec9 · eff5c41 · bdde63b · 86620ea · 이 회신 커밋.

### 1. 무엇을 바꿨나
- **1순위 보충 예고** (tools/game-page/game.tpl.html)
  - 목표 칩 줄과 첫 줄 사이에 띠를 넣었다(`#lane`, LANE=34). 왼쪽은 [이번] nextRefill[0], 오른쪽 흐린 쪽은 [다음] nextRefill[1]이다. 두 줄이 같이 떨어진다는 뜻으로 그리지 않는다.
  - 판 위에서 [이번] 앱 줄은 금색 테두리와 `×refillMatchCount` 꼬리표로 보인다.
  - 적중은 응답 beats의 spawn 줄이 예고 앱이고 count ≥ refillMatchCount일 때만 "예고 적중! ×10"으로 띄운다. 보상, 연쇄, 최종 판은 beats와 state 그대로다. 메모 Lv10의 추가 쌍도 beats에 오는 대로 그린다.
  - 필드가 생략되면(패턴 예약) "패턴 카드가 먼저 와요"를 띄운다.
  - 띠를 누르면 규칙을 설명하고, 처음 볼 때는 미루가 한 번 가르친다(learn lane).
  - 줄 높이 하한을 44에서 40으로 내렸다. 9줄은 57px 간격, 12줄은 780 높이에서 하단 메뉴 위에 들어간다.
- **2순위**
  - boardGoal은 띠 오른쪽 칩이다(폭발/3연쇄 진행, 진행 막대, +1칸 표시).
  - 축하는 같은 페이지 수명에서 id가 정확히 +1일 때 한 번만 한다(재실행·초기화 때 다시 하지 않음). 지급은 하지 않는다.
  - spamHeatPermille > 0이면 "과열 −10%" 칩을 띄우고 스팸 줄에 빨간 테두리를 친다. 탭하면 "스팸을 직접 밀면 줄지 않아요"를 설명한다.
  - 겹샌드위치는 boardGoal이 있는 판에서 star-labels copy.AllHands(7개)를 쓰고, 그 밖에서는 기존 5개 문구를 쓴다.
  - 일일 도전(chal)이나 boardGoal이 없는 판에서는 띠·목표·친밀도 지급을 숨긴다.
- **3순위**
  - nextActions에 deck, upgradeAll, star, mutation을 추가했다.
    - deck: currency=P이고 cost "0"이며 replaced가 있을 때만 "덱 교체: 옛앱 → 새앱"으로 띄우고, 같은 칸에서 setDeck한다. 그 외에는 덱 시트를 연다.
    - upgradeAll: upgradeN n=all이다.
    - star, mutation: 결제하지 않고 별 시트(premium)를 열어 해당 앱으로 스크롤한다.
  - 비용은 단위를 붙여 보인다(이용권 N장, 데이터 N, 무료 체험). conditional_effect는 "조건부 효과"로 쓰고 +0%로 단정하지 않는다.
  - bestUpgrade는 강화 시트 상단 "추천 강화"다. level은 바로 강화하고, star와 mutation은 별 시트로 보낸다.
  - setProgress는 덱 시트 아래에 세트·단계, owned/need, 부족 앱 아이콘으로 보인다.
  - resetAdvice와 runRecords는 초기화 시트에 보인다(정체 안내, 예상 ×, 지난 회차 대비 Lv10/25/50 도달 시간).
  - star-labels.v1.json을 빌드에 싣고 `$sl(section, id)`로 읽는다.
  - 패스는 "게임 속도 ×N"을 모두 걷어 냈다. 플레이 수입 +80%와 오프라인 정산 시간 ×3.5/×8로 바꿨다(카드, 가치표, 내 패스, 버프 칩, 태그·훅 문구). 가격과 구성은 그대로다.
  - 별 확률 안내는 starDisplay.chance가 하나라도 있을 때만 붙는다.
  - rankForStar 성공은 "Lv from → to"와 영수증 토스트(paidP)로 보인다.
  - 도전 점수 문구는 "{기준} = 1000점, 넘으면 10배마다 +1000점"이고, 상한 문구는 없앴다.
- **4순위**
  - S.miruBond가 있으면 그 hearts가 정본이다. 페이지의 옛 기기 하트(localStorage miruBond.h)는 더하지 않고 덮는다.
  - hello, pat, praise는 recordMiruBond로, 도전 성공은 claimMiruDare로 보낸다(거절되면 하트도 없음). 배터리가 떨어져 실패하면 recordMiruBond dareFailed를 보낸다.
  - Android GameBridge.call에 `claimMiruDare`와 `recordMiruBond`를 추가했다. 저장은 기존 changesState → save() 규칙을 따른다.

### 2. 통과
- i18n check ok, build ok.
- `playtest.js`: 본편(--growth-v1 없음), 8회 밀기, 실제 판, no errors.
- `onbtest.js`: 온보딩·재개·기존 세이브·QA 조작 통과. 온보딩 중에는 띠를 숨긴다.
- growthFixture 7종을 매번 새로 호출했고(--growth-v1), 모두 페이지 오류 0이다.
  - ticket, trial, research, voucher, syncRelease: 9줄에 띠·목표가 보였다.
  - challenge: 띠·목표·예고가 없었다.
  - setFire: 스팸 2번 밀기의 effectSources가 `set`, `set`이었다.
- 예고 30회 밀기(seed 3): 적중 13회. 목표 22/22 완료 시 id 1→2, 배터리 30→31, 다음 목표 chain3 0/14.
- 11줄과 스팸 과열(640×360 한국어, 780×360 영어): 띠 세 칩이 띠 폭 안에 있고 겹치지 않았다.
- 친밀도
  - 옛 기기 하트 50을 심어도 로드 후 화면은 코어 0이었다.
  - pat 4회, praise 1회, hello 2회를 보내면 코어 5(한도: pat 3, hello 1)다.
  - 도전 성공 1회차는 하트 0→3, 배터리 30→31, leftToday 2다.
  - 바로 다시 성공하면 거절된다(하트·배터리 그대로).

### 3. 실패 / 미검증
- 실패: 없음. 기준 커밋에서 따로 재현할 기존 실패도 이번 검사에서는 나오지 않았다.
- 미검증 1: 이 환경에 Android SDK가 없어서 GameBridge.kt 수정분을 컴파일·기기에서 확인하지 못했다. 시그니처는 코어(String, Long)와 맞춰 두었다. CI는 요청 시에만 돌린다.
- 미검증 2: 12줄 실판(백업 Board까지)은 만들지 못했다. 11줄 실판과 fitRows(12) 계산(780 높이: 마지막 줄 758 < 메뉴 763)으로 대신했다.
  - 640 높이 12줄은 하한 40px에 걸려 약 30px가 메뉴 밑으로 들어간다. 초소형 화면 한정이다.
- 미검증 3: 실제 플레이 시간이 쌓인 runRecords 비교(치트로 레벨을 올리면 0:00이 찍힘), dareFailed 실기 경로.

### 4. 재현
- 서버
  - `core/build/install/notification-cleaner-core/bin/notification-cleaner-core serve 8765 app/src/main/assets/game --growth-v1` (본편은 플래그 없이)
- 상태
  - `/api/growthFixture?kind=ticket|trial|research|voucher|syncRelease|challenge|setFire` (매번 새로)
  - 11줄 상태: `/api/new?seed=5` → `/api/cheat?level=60&wallet=100000` → `/api/buy?app=flash|calc|recorder&equip=1` → `/api/buyAssist?item=Board` → 힌트 밀기 12회
- 페이지: `index.html?notitle&noftue&noattend&auto=0&novn&lang=ko|en`

### 5. 실제 응답 예 (growth, seed 3, 첫 밀기 뒤)
```json
{"nextRefill":["memo","weather"],"refillMatchCount":10,"spamHeatPermille":0,
 "boardGoal":{"id":1,"kind":"burst","target":22,"progress":1,"reward":{"cells":1}},
 "miruBond":{"hearts":0,"level":1,"dareStreak":0,"memories":{}},"miruDareReward":{"cells":1,"leftToday":3},
 "bestUpgrade":{"kind":"level","appId":"alarm","gainPermille":148,"cost":"25","currency":"P","n":1}}
```
적중 밀기의 spawn beat: `{"t":"spawn","row":{"app":"alarm","count":10,...},"slot":0,"chain":1}`

### 6. 코어에 있으면 좋은 필드 (선택, 급하지 않음)
- 밀기 응답 `forecastHit: bool`. 지금은 spawn count ≥ refillMatchCount로 적중을 판정한다. 같은 앱 묶음이 다른 이유로 10개가 되면 오판할 수 있다.
- 미루 라이브 일러스트는 별도 화면 과제로 남겨 두었다.

## 12/18 인계 진행 중 — Android 브리지 수정 예고

- 대상: `app/src/main/java/com/graviton94/notificationcleaner/GameBridge.kt`의 `call()` 분기에 두 줄만 추가한다.
  - `"claimMiruDare" -> session.claimMiruDare(t)`
  - `"recordMiruBond" -> session.recordMiruBond(a.optString("event"), t)`
- 저장: 두 호출은 읽기 전용 목록에 없어서 기존 `changesState -> save()`로 저장된다. 다른 분기, 저장 규칙, 결제·순위 경로는 건드리지 않는다.
- 이유: 지금은 두 경로가 `else -> "{}"`로 떨어져서, 기기에서 미루 도전 보상과 인사·터치·칭찬 하트가 코어 저장(account.miruBond)에 남지 않는다.

## 12/15 발주 반입 + 팝업 레이어
- 받음: VFX 21 팝업 빛 12종(img/ui/fx), 아이콘 8종(img/ui/icon2), 미루 K 6장(img/ui/mascot/k01~k06). 원본은 docs/design/ui-assets/_sheets, docs/design/mascot/sheets/K.
- 획득 팝업: 사건 12종(spot·tier·stars·bolt·charge·card·voucher·warp·crown·mut·unlock·record). 빛 → 색칠한 정사각 칸 → 아이콘 순서. ★ 강화(k03)와 속도 패스(k02)에는 미루가 레벨업 화면처럼 카드 뒤 위쪽에서 올라옴(아랫부분은 카드에 가려짐).
- 내 패스 혜택 칸 아이콘 4종, 받기 구역 제목 아이콘 4종, 받기 맨 위 미루 k01.
- 움직이는 결과물 아티팩트 게시.

## 12/15 디자인 피드백 5건 + 비포·애프터 반영
- 비포·애프터 시안(내 패스 카드, 기록 카드, 받기 모음함) 코드에 반영. 내 패스 "이번 덤" → "이번 회차".
- 기록: 카드 사이·안쪽 여백 넓힘.
- 시트 제목: 한 줄 고정, 넘치면 글자를 14px까지 줄임(fitTitle). "앱 고유 능력 강화" 한 줄.
- 획득 팝업 배경을 사건별로(opts.fx: spot·tier·stars·bolt·card·warp·crown). 방사형 하나만 쓰던 것 정리. docs/design/popup-fx-recipes.md.
- 발주: 에셋 보드 VFX 21(팝업 배경 12종) + 패스·모음함 아이콘 8종, 미루 보드 K(SD 6장).
- 리드 큐 12(패스 속도 문구), 13(★ 시트 영어 제목) 추가.

## 12/15 제안 과제 1~7 (사용자: "전부 순차로")
1. 문장·배치 전수 점검(tools/game-page/copysweep.js, 360px ko·en 전 시트): 딱딱한 "~니다" 21개 해요체로, 덱 첫 안내 두 줄, 업적 요약 카드, 내 패스 혜택 화면을 큰 제목 + 표(지금 속도·초기화 보상·이번 초기화 덤·매일 데이터·광고 없이)로. 2dda7c4
2. 레벨업: 짧은 폰(360×640)에서 "새로 열림" 3줄 중 1줄만 보이던 것 → 목록이 먼저, 미루 그림은 남는 자리가 110px 이상일 때만. 짧은 화면은 숫자·줄 간격 줄임. 957077d
3. 잠긴 목표 팝업: 이름 두 번 → 한 번 + "Lv40부터 열려요", 잠긴 앱에 "앱 상점" 대신 "열리는 순서 보기"(레벨 길 카드). 0769650
4. 판 위 세트·조합 발동: swipe effectSources의 set·combination을 "연쇄 편집 : +1.2K P", "방어 + 점화 : 피버 +0.42%p"로 띄움. 값은 addedBeforeScalePShort·addedGaugeBp 그대로. 실제 발동 응답은 fixture가 없어 계약 모양 데이터로만 확인. d150e51
5. 렌더링: tools/game-page/sheetperf.js(CPU 4배). 앱 상점 189→120ms(처음 12줄만 먼저, 나머지는 열린 뒤 나눠 붙임). 기록은 docs/design/motion-perf.md. 9bdd4a4
6. vntest: 저장이 새것이 아니면 장면 등급이 달라져 실패하던 것 → 테스트가 직접 새 저장으로 시작. 단독·레벨 25 뒤 모두 통과. 14d2db1
7. 성공 화면 시안 v1: docs/design/mock/growth-success.html(.png). 이용권 충전, 변이 체험 중, 변이 연구 완료, 교환권 배정, 동기화 회수 결과, 일일 도전 중. 승인 뒤 fixture 오면 연결.
- 검증: growthtest·growthtest2 ko 통과, 옛 판 playtest·onbtest·paneltest·vntest 통과.

## 12/15 사용자 피드백 4건 (★ 시트 가시성, 강화 팝업, 초심자 카운트다운, 줄바꿈)
- ★ 시트 다시 짬: 앱 아이콘·이름·별 한 줄, 노란 상자 안에 효과 한 문장(조건이 같으면 바뀌는 숫자만 "0 → 8%"로 강조, 조건이 바뀌면 두 줄), 다음 도약은 작은 한 줄, 버튼 한 영역. 결제 가능한 앱은 초록 테두리. 줄 순서는 열 때 고정(결제 가능 → 강화 가능 → 잠김 → 최고 단계). 강화권 수는 상단 지갑 칸으로. 남은 단계 합계는 결제 확인창으로 옮김.
- 강화 팝업: 원인은 팝업 CSS가 아이콘 안의 모든 그림을 84px로 늘려 테두리 그림과 앱 그림이 겹친 것. 바깥 그림만 크기 지정하도록 고침. 이제 새 ★ 테두리를 두른 아이콘, "강화!" 도장, 이름 아래 별 5개, 쓴 강화권, 효과 전후 한 문장.
- 초심자 패스: "설치 후 7일만 · N일 남음" → 스타터와 같은 시:분:초 카운트다운(코어의 rookieDaysLeft와 UTC 날짜 경계 기준). 성장판에선 칩 수치도 rookieNow·rookieDays·rookieDaily 값.
- 줄바꿈: 게임 전체에 단어 중간 끊김 금지(keep-all), 제목·버튼·짧은 문구는 줄 길이 균형(text-wrap:balance), 긴 문단은 마지막 줄 한 단어 방지(pretty). 월간 패스 문구 "광고 없이 보상 받고 / 매일 데이터까지!".
- 검증: growthtest·growthtest2 ko·en 통과, 옛 판 테스트 재실행.

## 12/15 성장판 2차 납품 · 덱과 환생 (기준 cc7d968, 1차 b2162e2 위)
1. 브랜치·커밋: ccr-9efafd3c-bh5fdz (pilot에도 같은 커밋). 화면 SHA는 이 항목을 담은 커밋.
2. 연결한 화면·계약 (growthEdition=1 + 필드가 있을 때만)
   - 덱 시트 "★ 세트": 지금 발동 중(deckSynergies·activeCounterBp, 실제 적용값 그대로), nearStarSet(set_first_steps, 모자란 앱 ★현재→목표), readyStarSets 카드 → 누르면 그때 한 번 deckPreview(현재 덱) → 같은 id·tier 계획으로 이동.
   - 계획 카드: 단계·효과(gaugeBp는 %p, burstPermille은 %로 단위만 바꿈), relay·firewall 설명 원본, 앱별 ★/목표·gate 6종, preparation(Acquire·PlayerLevel·AppRank·칸·준비), keepData 필요량·부족분, 심화(mastery depth·active·nextPeak·nextValue·앱별 최고 Lv·남은 ★), preview·sustainPreview의 기본 수입 전후·빠지는 앱·약해지는 세트 → "이 덱으로 바꾸기" 확인창 → setDeck(미리보기 apps 그대로).
   - starCombinations: 조합 이름, counterBp와 star_counter, 비용·부족, lowerBasePower면 star_mix_tradeoff 경고, ready+apps면 같은 확인 후 setDeck. 하단 star_mix_budget.
   - 강화 시트 "덱 범위 강화": deckUpgrades.lines(전체·권역·카테고리, 이름은 구성 앱의 권역/카테고리), +1단계·+N단계 견적 → buyDeckUpgrade(id, rank, n=count, run). 빠진 줄은 단계 유지 표시. 회차 한정 안내.
   - ★ 시트: 변이 체험(mutationTrial 후보 → 확인 후 startMutationTrial, 상태 5종 표시), 변이 연구(researchOffers → 데이터 확인창 → researchMutation), ★5 앱의 변이 후보 줄(rankPath.mutationCategory·Partner·RankRequired·SyncsLeft)과 kind=mutation rankGoal은 따로 P만 쓰는 확인. 교환권(starVouchers targets → assignPrestigeStar, mutation targets → assignPrestigeMutation).
   - 초기화·동기화: "★ 회수해서 다시 배정" — 기본은 아무것도 안 고름(전부 유지, 기존 호출 그대로). 고를 때만 generation·stars·mutation을 reset / syncConfirmed / syncWithUpgrade에 덧붙임. 한도(reset/syncReleaseLimit) 넘게는 못 고름. 동기화 견적·유실 복구 흐름은 그대로.
   - 공통: 한 번에 한 요청(이중 탭 막음), 실패하면 "조건이 바뀌어 다시 불러왔어요" 후 전부 다시 읽기만. 자동 장착·구매·연구 없음.
3. 검증 (브라우저, JVM 개발 서버 --growth-v1)
   - 새 테스트 `node tools/game-page/growthtest2.js <out> ko|en`: set fixture — 준비 카드 표시, 계획 보기만으로 변화 없음, 확인 취소 시 변화 없음, 확인하면 미리보기 덱 그대로 장착되고 방어 발동, 초기화 회수 고르기 → 다음 세대·교환권 1장. mutation fixture — 덱 범위 강화 표시, 오래된 rank는 구매 0, 정상 1단계 구매, 노블록스 ★5 변이 후보 줄과 P 강화 버튼. ko·en 360px 통과, 가로 넘침·페이지 오류 0, 화면 문구 구멍 0.
   - growthtest.js(1차)도 ko·en 다시 통과. 옛 판: playtest·onbtest·rendertest·paneltest·vntest 통과, ★ 시트·상점 옛 경로 유지. vntest는 평소 순서(playtest→onbtest→vntest)에서 통과, 새 서버에서 단독으로 돌리면 장면 등급 3건(merged·sd)이 실패함 — 서버 상태에 따라 달라지는 테스트로, 이번 변경 전부터 그랬는지는 확인 못 함.
4. 스크린샷: growthtest2가 <out>/{ko,en}-1~7.png(준비 카드, 계획, 바꾼 뒤, 회수 고르기, 교환권, 덱 범위 강화, 변이 후보).
5. 미검증·발견
   - 변이 체험 시작·연구 확정·교환권 배정 성공 경로는 fixture에 후보/대상이 없어 화면만 확인(버튼·확인창 코드 경로는 같음). 동기화 회수도 fixture에서 syncReleaseLimit=0이라 미확인.
   - swipe 응답 effectSources(set·combination, addedGaugeBp)의 판 위 표시는 아직 안 만듦(기존 연쇄 표시만). 다음 작업.
   - 일일 도전 중에는 필드가 없어 모든 새 영역이 숨는 것은 코드 경로로만 확인(도전 fixture 없음). Android 미확인(SDK 없음).
   - ko에서 성장판 백업 상점 라벨 일부가 core-ko 문구표에 없음(화면엔 한국어 원문이 그대로 나와 문제는 없음, en은 구멍 0).
6. 주도 세션 요청
   - 성공 경로 fixture: kind=trial(mutationTrial.status=available, 후보 1개), kind=research(researchOffers 1개 + 데이터 2000 이상), kind=voucher(starVouchers 1장 + targets 1개 이상), kind=syncRelease(syncReleaseLimit≥1). 각각 현재 상태를 교체하는 개발 전용으로.
   - 일일 도전 진입 상태 fixture(성장판에서 도전 격리 확인용).
   - deckUpgrades.lines에 표시용 이름 키가 없어 구성 앱의 권역/카테고리 이름을 빌려 씀. 권역·카테고리 id→이름이 core 문구표에 있으면 그걸로 바꾸겠음(필드 예: lines[].label, 문자열).
7. 다음: 판 위 effectSources(세트·조합 충전) 표시, 환생 전후·재실행 복원 점검, 사용자 실기기 확인 대기(빌드는 요청 시).

## 12/15 성장판 1차 납품 · 구매와 보존 (기준 cc7d968)
1. 브랜치·커밋: ccr-9efafd3c-bh5fdz (pilot 브랜치에도 같은 커밋). 기준 cc7d968, 화면 SHA는 이 항목을 담은 커밋.
2. 연결한 화면·계약 (growthEdition=1일 때만, 필드 없으면 옛 경로 그대로)
   - ★ 시트: starDisplay 현재/다음 줄을 star-effects 원본으로({amount}만 교체), 계단(breakpoint)·남은 합계, rankPath 게이트 4종(acquire·player_level·app_rank·ready).
   - rankForStar(app,quoteId): P만 쓰는 별도 확인창 → 성공 뒤 bm 다시 읽음. ★ 결제와 이어서 자동 실행 안 함.
   - premium(app,voucher 0|1,targetStar,quoteId): 데이터·강화권 버튼 따로, 각자 확인창. 실패 star_requote/rank_requote/item_requote는 문구 띄우고 전부 다시 읽기만(재시도 없음).
   - starReceipt 카드: 결제 직전 → 적용 직후 효과, 실제 쓴 강화권/데이터.
   - 소모품: 상점과 방전 도움말 모두 itemOffer(ticket 우선, data는 금액 확인) → buyItem(item,quoteId). 못 쓰는 이유 item_* 5종. 영수증으로 실제 차감 토스트.
   - 패스: overclockCounted=false면 pass_clock_excluded 줄. 스타터·초심자 문구는 starterVouchers·starterItemCounts·rookie* 값.
   - 강화 시트: Lv 현재/상한, 다음 ★ 자격, 다음 큰 도약(rank_major) 또는 상한. 성장판에서 "가치 ×2" 줄 뺌.
   - 성장판 문구는 build.py가 docs/content/star-copy.v1.json·star-effects.v1.json을 따로 넣고 $g()/starLine()으로만 읽음(i18n/ko.json과 안 섞음). 화면 새 키는 item_next_reset 하나.
   - GameBridge.callLocked: premium(voucher 0/1 검사·targetStar·quoteId), rankForStar, buyItem(quoteId), buyDeckUpgrade, startMutationTrial, researchMutation, assignPrestigeStar/Mutation, reset·sync·syncConfirmed·syncWithUpgrade의 generation/stars/mutation을 DevServer와 같게 전달. 저장 판정은 기존대로(조회 외 전부 저장). 성장판 켜는 진입은 안 만듦.
3. 검증 (브라우저, JVM 개발 서버)
   - 새 테스트 `node tools/game-page/growthtest.js <out> ko|en` (서버 `serve 8765 app/src/main/assets/game --growth-v1`, fixture first를 테스트가 직접 새로 읽음): ko·en 360px 23항목 통과. 자격 전 결제 버튼 없음, rankForStar가 데이터·강화권 안 씀, 오래된 ★ 견적 → 차감 0, 확인 취소 → 차감 0, 강화권 2장으로 시계 ★1, 영수증 표시, 오래된 소모품 견적 → 데이터 차감 0, 상한 표시, 패스 문구, 가로 넘침 없음, 문구 구멍 0, 페이지 오류 0.
   - 옛 판(구 서버): playtest·onbtest·vntest·rendertest·paneltest 통과. ★ 시트·상점에 견적 버튼 0(옛 경로 유지).
4. 주요 스크린샷: growthtest가 <out>/{ko,en}-1~6.png로 남김(★ 시트, 자격 뒤 두 결제, 영수증, 상점, 강화, 패스).
5. 미검증·발견
   - Android에서 확인 못 함(이 환경에 Android SDK 없음, GameBridge.kt 컴파일 미확인). CI·APK는 요청 전까지 보류.
   - 이용권이 있는 상태 fixture가 없어 "마지막 이용권 뒤 재탭"은 코드로만 막음(성공 후 새 견적이 data면 확인창을 다시 거침).
   - 일일 도전 중 ★ 시트·환생 전후·재실행 복원은 2차와 함께 확인 예정.
6. 주도 세션 요청
   - 이용권 보유 fixture(예: /api/growthFixture?kind=ticket, Battery 이용권 1장 + 데이터 충분) — 마지막 이용권·이중 탭 검사용.
   - 확률형 앱 표시: starDisplay에 확률 앱 표시 필드(예: chance:true, bool)가 있으면 star_chance_note를 그 앱에만 붙임. 지금은 시트 하단 공통 안내로 둠.
   - rankForStar 성공 응답에 지급 요약(fromRank, toRank, paidP 십진 문자열)이 있으면 결과를 추정 없이 보여 줄 수 있음. 지금은 다시 읽은 레벨만 표시.
7. 다음: 2차(세트 발견·완성, 덱 P 강화, 변이, 환생 재배치)를 이어서 진행.

## 12/13 시스템 UI 움직임·유리 1차 (성능 우선)
- 규칙 문서 docs/design/motion-perf.md 새로 씀. 핵심: 플레이 중 남는 것엔 블러 금지(판이 매 프레임 다시 그려져서), transform·opacity만, 긴 목록은 화면 밖 줄 건너뜀.
- 토스트: 블러 빼고 반투명+밝은 테두리. 같은 조건 3회 반복에서 매번 더 부드러움(긴 프레임 13→5~6).
- 도크: 반투명 유리 느낌(블러 없음).
- 메뉴 사이 이동: 도크 순서 방향으로 30px 밀려 들어옴(공유 축). 결정 팝업·복귀 카드 등장은 살짝 튕김.
- 상점·도감 목록 content-visibility(상점 그리기 약 18%↓).
- 시트는 원래대로 불투명(판이 멈춘 상태라 블러가 이득 없음), 판 축소 연출은 판을 계속 그려야 해서 안 넣음.
- 테스트 5종 통과. CI(af2afc5): 9efafd3c는 debug APK·smoke·fresh touch light·dark 모두 통과(run 49129806049). pilot은 APK 성공, smoke·dark는 에뮬레이터가 앱 창 포커스를 못 받음(인프라, 같은 소스가 다른 브랜치에선 통과).

## 12/13 결정 팝업 스티커 2종 반입
- pop_warn(지우기), pop_cloud(저장 충돌) 잘라서 tools/game-page/ui/asset/에. 원본 시트 docs/design/ui-assets/_sheets/ui-popup.png. 결정 팝업 4종 모두 스티커. 에셋 보드 대기 0.

## 12/13 결정 팝업은 게임 층으로 (사용자: "결제랑 되돌릴 수 없는 건 층을 올려야")
- 확인창(#cf)을 3층 결정 팝업으로: 큰 스티커(현금 결제 카드·영수증, 데이터 사용은 데이터 아이콘), 큰 가격, 외곽선 버튼. 결제·사용 초록, 지우기 빨강, 저장 충돌 파랑.
- 버그 수정: 데이터로 사는 것(아이템, 프리미엄)도 버튼이 "결제"로 나오던 것 → "사용".
- 지우기 경고·클라우드 스티커 2종 발주 다시 올림(ui-popup). 받기 전엔 색 선 아이콘.
- ui-style-roles.md: 0층은 알림 줄·토스트·로그인·실제 Play 결제 창만. 결정 팝업은 3층.

## 12/13 UI 계층 규칙 정리 (사용자: "안드로이드 기본 UI를 유지할 것")
- docs/design/ui-style-roles.md를 6개 층(폰·HUD·시트·게임 팝업·미루·연출)으로 다시 씀. 폰이 원래 하는 일(확인 대화상자, 토스트, 알림 줄, 로그인)은 머티리얼 기본 그대로.
- 되돌림: 결제·지우기·저장 충돌 확인창을 안드로이드 대화상자로(선 아이콘). 지우기 확인만 버튼이 오류 색. 복귀 카드 껍데기의 만화 외곽선도 뺌(3층 규칙: 껍데기는 부드럽게, 버튼만 외곽선). 시계 스티커는 유지.
- "팝업 아이콘 2종" 발주 취소(0층이라 스티커 불필요). 에셋 보드 대기 0.

## 12/13 스토어 스크린샷 새로 찍음 (ko·en)
- 밝은 테마만이라 6장 모두 밝게. 구성 바꿈: 연쇄 콤보 · 강화 · 레벨업(미루) · 덱 · 앱 도감 68종 · 일일 도전. 옛 컷(숫자 폭발, 앱 상세, 내림창, 출석)과 옛 문구(환생, 타임어택 목록) 삭제.
- tools/brand/capture-shots.js: 사라진 __dbg.pop/swipeHint 대신 실제 손가락 밀기, 레벨 40·앱 대부분 구매한 중반 세이브. render-shots.js·screenshot.html 문구 갱신.
- 결과: docs/design/brand/screens/{ko,en}/1~6. 영어 누락 문자열 0.
- 발견(안 고침): 9:16(390×693) 화면에서 레벨업의 "새로 열림"이 첫 줄만 보이고 나머지는 미루 그림 뒤로 가려짐. 짧은 폰에서도 같음.

## 12/13 팝업 선 아이콘 → 스티커
- 결제 확인창(#cf): 팝업 규칙대로 굵은 외곽선·눌리는 버튼. 결제는 카드·영수증 스티커(asset-paid), 지우기는 빨간 버튼. 제목 굵게.
- 복귀 카드: 시계 선 아이콘 → clock.webp 스티커, 카드·버튼에 굵은 외곽선.
- 레벨업 "새로 열림": 카드는 카드 스티커, 도우미는 강화 스티커, 덱 칸·초기화·성장은 asset-deck/resets/upgrade 스티커.
- 남은 선 아이콘 2개(지우기 경고, 저장 충돌·동기화 클라우드)는 에셋 발주 보드에 "팝업 아이콘 2종"으로 발주(commissions.json ui-popup). 받기 전까진 색 입힌 선 아이콘.
- 토스트의 작은 선 아이콘은 팝업이 아니라 그대로 둠.

## 12/13 화면 점검(한국어·영어·360px)
- 다크 모드: 게임은 밝은 테마만 씀(bab9c63 이후). 점검할 게 없음.
- 고침: 영어 레벨 길 "Just 1 more levels" → 1일 때 road_say_1 키로 단수 문장. 설정의 "테마: 폰 밝기 따라감" 줄 삭제(밝은 테마만이라 틀린 말).
- 이상 없음: 레벨 길, 목표 팝업(잠김 j06 포함), 목표 칩·연속 배지, 회차 요약, 일일 도전(영어 360px에서 순위 머리 2줄, 괜찮음), 도감, 복귀 카드 j07, 판 이벤트 줄.
- 남은 작은 점(안 고침): 잠긴 목표 팝업이 제목과 본문에 이름을 두 번 말함, 앱이 잠겨도 "앱 상점" 버튼이 보임.
- tools/game-page의 쓰지 않는 테스트 PNG 20개 삭제(card-*.png, dnd.png, gear.png).
- 테스트: playtest·onbtest·vntest·rendertest 통과.

## 12/12 테스트 APK 빌드
- 소스 b7c9285 기준(역할별 스타일, 레벨 길 한 줄씩, 카드 스티커, 회차 기록, 연속 배지, 목표 칩, 마스코트 J 연결). 이 커밋에서 Android CI 실행.
- 결과(f8e9c66, 두 브랜치 같은 소스): debug APK 둘 다 성공(notification-cleaner-debug). Fresh touch light 둘 다 통과. smoke는 9efafd3c 통과·pilot은 WebView 페이지가 닫힘(인프라). Fresh touch dark는 pilot 통과·9efafd3c는 타이틀 밀기가 touchcancel로 끊김(에뮬레이터). 같은 코드에서 네 검사 모두 한 번 이상 통과.

## 12/12 마스코트 J 화면 연결
- 화면 안에 박기: j03 일일 도전 머리(시계 그림 대신), j04 이번 주 순위 머리(왕관 대신), j05 도감 머리, j06 잠긴 목표 팝업(레벨 잠김일 때).
- 사용자 의견으로 억지로 넣은 3곳(설정·회차 기록·자리 비운 동안 카드 머리)은 빼고 미루 대화창 SD로만: j07 복귀 인사(오래 비웠을 땐 i08 유지), j02 최고 기록 갱신 대사(b09 대신), j08 메뉴 도크 안내 "설정이랑 다른 것도 다 여기요!"(g10 대신).
- QA 훅 window.__sheet(kind), window.__ret(o, ms) 추가.

## 12/12 마스코트 J 끝 · 레벨 길 미루 교체
- j04 메달, j06 자물쇠 2차분 반입(같은 방식). j01 망원경은 계속 제대로 못 들어서 취소.
- 레벨 길 카드 미루: b09(트로피) → 기존 a02(손가락으로 가리키기).

## 12/12 마스코트 J 1차 반입 (5장)
- j02 클립보드, j03 스톱워치, j05 도감판, j07 바구니, j08 렌치: miru_cutout.py in → 480×480(기존 SD와 같은 크기·흰 테두리) → tools/game-page/ui/mascot/j0N.webp. 원본은 docs/design/mascot/sheets/J/.
- j01·j04·j06은 구도가 안 맞아 보드에서 프롬프트 수정(정면, 소품을 가슴 앞에 크게). 화면 연결은 아직.

## 12/12 마스코트 J 발주서 (8종)
- 미루 자세가 안 맞거나 없는 화면 8곳: 레벨 길(망원경), 기록판(클립보드), 일일 도전(스톱워치), 주간 순위(메달), 도감(책), 잠긴 기능(자물쇠), 복귀 정산(바구니), 설정(렌치).
- 발주는 '미루 발주 보드' 아티팩트에만 둠(SD 틀 = 캐릭터 시트 + SD 화풍 정본, 흰 테두리 없음, 마젠타 배경, 보라·분홍 금지). 같은 날 보드의 끝난 발주는 한 줄 표로 줄임. 받으면 commissions.json deliveredSheets에 기록.
- 레벨업 선택지 검토 항목에 사용자 의견(매 레벨 선택은 너무 복잡) 추가.

## 12/12 레벨 길 한 줄에 하나 · 방해 금지 카드 다시 자름
- 앞으로 열리는 것: 같은 레벨 항목을 가로로 묶던 것을 항목마다 한 줄로(최대 6줄). 이름이 잘리지 않음.
- card_dnd: 이전 자르기에서 보라색 원 안쪽이 마젠타 배경으로 잘못 처리돼 검게 날아감. 테두리에 닿은 마젠타만 배경으로 보는 방식으로 다시 자름. 나머지 9장은 이상 없음.

## 12/12 UI 스타일 역할별 통일 (화면 세션)
- 규칙 문서: docs/design/ui-style-roles.md. 시트·목록·판 위 칩은 부드럽게, 팝업·보상·배지·말풍선은 만화 외곽선.
- 초기화 시트의 "이번 회차 기록" 칸: 만화 → 부드럽게(시트 안이라서).
- 판 위 칩 설명 팝업(목표·과부하·에너지 등): 진행 막대와 버튼에 외곽선.
- 레벨 길 카드 막대도 같은 외곽선 막대로 맞춤.
- 획득·보상 팝업 버튼(초록·금색)에 외곽선.
- 확인: 목표 팝업, 에너지 팝업, 레벨 길, 초기화 시트, 획득 팝업을 실제 해상도로 봄. playtest·onbtest·vntest·rendertest·paneltest 통과.

## 상대에게 요청 (주도 세션) — 검토 항목: 레벨업 때 3개 중 하나 고르기 12/12
- 출처: Vampire Survivors·Survivor.io류의 핵심 성공 요인. 레벨업마다 무작위 강화 3개 중 1개를 직접 골라, 매 회차 덱이 조금씩 다르게 자라게 함.
- 지금 우리: 레벨업 때 열리는 앱·카드·기능이 고정 순서(레벨 길). 고르는 재미와 회차마다 다른 빌드가 없음.
- 검토해 줄 것: ① 규칙으로 넣을 가치(회차 반복 동기·리텐션 기대) ② 넣는다면 고를 거리 후보(예: 앱 줄 수익 +%, 특정 지역·분류 시너지 +, 연쇄 한도, 배터리 회복, 카드 쿨다운) ③ 경제 영향(초기화 주기·파일 수급) ④ 고정 해금(레벨 길)과의 관계: 해금은 그대로 두고 '덤 강화'로 얹을지.
- 결정되면 화면 세션이 할 일: 레벨업 화면 v3에 카드 3장 고르기 단계, 덱·기록판에 이번 회차 고른 강화 표시. 가챠처럼 보이지 않게(뽑기 연출·재화 소모 없이 3장 공개 후 무료 선택).

- 사용자 의견 (12/12 추가): 우리 게임은 고를 거리가 많지 않고, 매 레벨마다 새 강화를 고르게 규칙을 바꾸면 게임 로직이 너무 복잡해진다. 그래서 매 레벨 선택은 하지 않는 쪽으로 본다.
- 그래도 검토해 볼 가벼운 안: ① 큰 고비 레벨(예: 10레벨마다)에서만, 이미 있는 것(다음에 열 카드·도우미 중 2개) 중 어느 것을 먼저 열지 고르기. 새 규칙 없이 열리는 순서만 바뀜. ② 아예 넣지 않고 지금 레벨 길 유지. 둘 중 판단 부탁.
## 12/12 목표 칩 다시 그림
- 글자만 있던 '손전등 구매!' 캡슐을 [앱 아이콘 · 이름 · 상태 알약]으로. 진행 중엔 알약에 %·금색 채움(Lv 칩의 파란 채움과 같은 방식), 살 수 있으면 초록 '구매' 알약 + 금색 테두리 숨쉬기(모션 줄이기면 멈춤). 레벨 잠금 목표는 흐린 아이콘 + 'Lv N'.
- 살 수 있을 때 진한 남색 테두리로 바뀌던 규칙 제거. 읽기용 aria-label은 기존 문구 유지. i18n goal_buy_short.

## 12/12 흥행작 흡수 6차: 연승 배지 (Royal Match·Candy Crush 연승)
- 터지는 스와이프가 2번 이상 이어지면 목표 칩 오른쪽에 불꽃 'N연속' 배지(#stage-streak). 2~4 주황, 5~7 빨강, 8+ 보라. 늘 때마다 튀어 오르고, 끊기면 흔들리며 사라짐. 배지가 뜨면 목표 칩 폭을 58%로 줄여 겹치지 않음. 첫 안내 중·일일 도전 중엔 안 보임, 모션 줄이기면 움직임 없음.
- 기존 3·5·8·12… 말풍선은 그대로. QA `__streak(n)`. i18n streak_badge.
- 검수: 한/영 393px, 3·6·12연속과 끊김(숨김). playtest·onbtest·vntest·rendertest 통과.
- CI 4bda454: pilot 전부 성공, 9efafd3c는 어두움 첫 터치가 에뮬레이터 앱 포커스 실패(App verification incomplete, 기반 문제)만.

## 12/12 기록판 문구 바로잡음
- 메뉴 '내 기록' 머리의 '초기화 후에도 유지'(kept_through_resets)를 '한 방·연쇄는 이번 회차 기록'(rec_run_note)으로 바꿈. 최고 한 방·연쇄는 newGame에서 새로 시작하므로. 초기화 횟수·모은 백업파일은 그대로 유지 값.

## 12/12 CI ca0902a 결과와 smoke 드래그 재시도
- pilot: 전부 성공(debug·smoke·첫 터치 밝음/어두움). 9efafd3c: 첫 터치 둘 다 성공, smoke만 실패: 피버 연쇄 단계의 실제 드래그가 에뮬레이터에서 안 먹혀 swipes 60≠61.
- smoke: 드래그 후 3초 안에 swipes가 안 늘면 한 번 더 드래그.

## 12/12 CI f851a25 결과와 첫 터치 대기 보완
- ccr-9efafd3c: debug·smoke·첫 터치(어두움) 성공, 첫 터치(밝음) 실패. ccr-miru-live-pilot: debug·첫 터치 둘 다 성공, smoke 실패(에뮬레이터 WebView 페이지가 닫힘, 같은 커밋이 다른 브랜치에선 통과).
- 밝음 실패 원인: 레벨업 카드 확인 탭이 카드가 들어오는 중이라 무시됨(click prevented) → 12초 안에 다음 대사가 안 떠 실패 기록, 6초 뒤 다시 탭해서 진행. 대기 8초 후 한 번 더 탭하고 17초 더 기다리도록 고침.

## 12/12 흥행작 흡수 5차: 이번 회차 기록 (Balatro 회차 요약)
- 초기화 시트의 받을 파일 아래에 '이번 회차 기록' 카드: 최고 한 방, 최고 연쇄, 도달 레벨, 모은 앱(스티커 아이콘 + 굵은 외곽선 칸), 플레이 시간, 스와이프 수. 초기화 버튼을 한 번 눌러 확인 대기 상태가 되면 금색 강조.
- 엔진 값만 사용(bestSwipe, bestChain, swipes, runActiveMs는 newGame에서 새로 시작하므로 회차 기록이 맞음). i18n run_* 6개.

## 12/12 이벤트 카드 스티커 10종 적용
- UI 22 시트 수령(1번 업데이트는 새로고침 화살표로 재발주). 잘라 분홍 테두리 제거 후 tools/game-page/ui/card/card_*.webp(192px).
- cardArt/cardImg로 레벨 길, 덱 카드 목록, 카드 획득 팝업, 판 위 이벤트 카드 줄에 연결. 이미지가 아직 안 뜨면 기존 선 아이콘으로 그림.

## 12/12 배터리 칸 외곽선·레벨 길 아이콘·카드 발주
- 배터리 바닥 카드의 칸 묶음을 굵은 외곽선 배터리 몸통(오른쪽 꼭지 포함) 안에 넣음. 채워지는 칸도 둥근 모서리로 칸 안에 들어가게 함.
- 레벨 길: 도우미는 받아 둔 boost 스티커, 이벤트 카드는 카드별 선 아이콘으로 표시.
- 발주서 UI 22 이벤트 카드 스티커 10종 작성(docs/design/commission-ui22-event-cards.md, commissions.json pending ui-cards). 받으면 img/ui/card/로 연결.

## 12/12 레벨 길 카드 디자인 통일
- 레벨 칩 카드를 배터리 바닥 카드와 같은 틀로 바꿈: 미루(b09 트로피) 말풍선, 테두리 패널 안 진행 막대, '앞으로 열리는 것' 소제목, 굵은 외곽선 줄 목록. 가장 가까운 칸은 노란 바탕과 파란 레벨 배지.
- i18n road_say, road_title 추가. playtest, onbtest 통과, 한/영 393px 화면 확인.

## 12/12 흥행작 흡수 4차: 레벨 길 (Brawl Stars·Clash Royale 트로피 로드)
- Lv 칩을 누르면 "레벨이 오르면 앱·카드·기능이 열립니다" 한 줄뿐이던 카드에, 다음 레벨까지 진행 막대와 앞으로 열릴 5단계 길을 넣음(레벨·아이콘·이름·몇 레벨 뒤, 가장 가까운 단계 강조).
- i18n: road_to_next, road_gap. 회귀 통과: playtest, onbtest, paneltest.

## 12/12 CI 전부 초록 (run 48923587239)
- debug APK · 스모크 · 첫 실행 터치(라이트·다크) 모두 성공. 12/5부터 이어진 기기 테스트 실패 해소.
- 게임 쪽 원인은 전부 안드로이드 11 기본 WebView(Chrome 83) 호환: `||=`, 부분 키프레임, `inset:` 단축 속성, replaceChildren, getAnimations. build.py 검사·자동 변환과 페이지 맨 앞 보충 코드로 처리.
- 테스트 쪽: 현재 온보딩(알림 제안 "나중에"), 미루가 알려 주는 다음 행동, 느린 에뮬레이터 대기 시간에 맞춤.

## 12/12 첫 실행 터치: 온보딩 끝까지 통과, getAnimations 보충
- 에뮬레이터(안드로이드 11)에서 타이틀→온보딩 전체→첫 구매·강화·모두 강화·5연속 강화·알림창·배터리 카드·레벨업 카드·65초 복귀까지 통과(run 48916050820, 다크).
- 남은 실패: getAnimations(Chrome 84) 없음 → 페이지가 직접 만든 애니메이션 목록으로 대신 답하게 보충. Lv 10 이후 스와이프가 멈춘 것도 이 오류(레벨업 연출)와 관련 있을 수 있어 다음 실행에서 확인.
- 테스트 스크립트: 알림 받기 제안에 "나중에", 시작 확인은 인사 다음 단계로 넘어갔어도 통과로.

## 12/12 첫 실행 터치 4차: replaceChildren 보충 (3차: inset) 원인: inset 단축 속성
- 진단 결과 타이틀이 받은 터치 이벤트가 0개. 이전 진단의 insetSupported:false가 원인 — 안드로이드 11 기본 WebView(Chrome 83)는 `inset:` 단축 속성을 모름(87부터). 타이틀 장면과 여러 덮개가 위치·크기를 잃음.
- 수정: build.py가 모든 `inset:` 앞에 top/right/bottom/left를 풀어 씀(45곳). 최신 기기는 화면 변화 없음.
- 같은 날 진단용으로 타이틀이 받은 포인터 이벤트를 __boot.ptr에 기록.

## 12/12 CI 스모크 전부 통과 · 첫 실행 2차 원인 수정
- 스모크(구매·초기화·확인·v2·짧은 복귀·9연쇄 프레임) 전부 통과(run 48902253963).
- 첫 실행 터치 2차 원인: 안드로이드 11 WebView는 처음이나 끝 키프레임에 속성이 빠진 animate()를 거부함 → 타이틀에서 시작이 막힘.
- 수정: 페이지 맨 앞에서 animate()를 감싸, 거부되면 빠진 속성을 현재 스타일로 채워 다시 실행. 옛 WebView처럼 거부하게 만든 브라우저에서 시작·인사 단계 도달, 오류 0.

## 12/12 흥행작 흡수 3차: 강화 화면에 다음 해금
- Egg, Inc.·Melvor처럼 다음 해금이 늘 보이게, 강화 화면 위에 "다음 해금 · Lv N 이름" 카드를 넣음. 다음 레벨에 열리면 레벨 진행 %와 막대를 보여 줌.
- i18n: up_next_unlock, up_next_gap, up_next_soon (ko/en).
- 회귀 통과: paneltest, costest.

## 12/11 흥행작 흡수 2차: 목표 칩이 움직이는 게 보이게
- 로열매치·캔디크러시처럼, 한 판으로 목표 %가 오르면 화면 위 목표 칩이 통 튀고 밝아짐(동작 줄이기에서는 정지).
- 큰 연쇄 뒤 흰 번짐 점검: 0.6초 안에 사라지고 2.8초 뒤 판이 깨끗함 → 승인된 연출이라 그대로 둠.
- 회귀 통과: playtest, vntest, onbtest, rendertest.

## 12/11 기기 첫 실행 0% 멈춤 원인 수정
- 원인: 954564b에서 넣은 `||=` 문법. CI 에뮬레이터(안드로이드 11)의 기본 WebView는 이 문법을 못 읽어서 게임 스크립트 전체가 실행되지 않음 → 로딩 0%, 부트 기록도 비어 있었음.
- 수정: `a = a || b` 형태로 바꿈. build.py가 앞으로 `||=`, `&&=`, `??=`를 쓰면 빌드를 막음.
- 스모크 vfx 단계: 데스크톱에서는 통과. 기기에서 어디서 멈추는지 보이게 단계 기록을 더 나눔.

## 12/11 사용자 피드백: 연쇄 첫 안내 삭제 · 고유 효과 첫 카드 새 디자인
- "위에서 떨어진 알림도 닿으면 연쇄가 이어져요!" 첫 안내 삭제.
- 앱 고유 효과를 처음 볼 때 뜨는 카드("시계 / 다음 새 줄도 시계")가 밋밋하던 것을 다시 만듦.
  - 그 앱 색 그라데이션 카드에 흰 테두리, 앱 아이콘, "고유 효과" 노란 배지, 굵은 외곽선 글자.
  - 뒤에서 빛살이 돌고, 터지는 빛과 효과음이 남. 크게 튀어나왔다가 흔들리며 자리 잡음(동작 줄이기에서는 정지).
- 시너지 표가 연쇄마다 겹쳐 쌓이던 것을, 새 표가 이전 표를 대체하게 고침.
- 회귀 통과: playtest, vntest, rendertest, onbtest.

## 12/11 흥행작 흡수 1차: 시너지 배수 표시 · 연속 펑 · 연쇄 안내 겹침
- docs/design/frontline-benchmarks-screen.md 새로 씀(Balatro·Block Blast·Royal Match·방치형에서 화면으로 가져올 것).
- Balatro: 시너지가 붙은 폭발이면 빨간 배수판에 "시너지 ×1.25" 표가 붙고 배수가 실제로 오름(×2 → ×2.4). 지금까지는 시너지가 배수판에 안 보였음.
- Block Blast: 폭발이 난 밀기가 연속되면 3·5·8·12번째(이후 4번마다)에 "연속 펑 N번!" 표시. 지급은 없음.
- "위에서 떨어진 알림도…" 첫 안내가 칩·배수판과 목표 칩에 겹치던 것을 아래로 내림.
- 회귀 통과: playtest, vntest, rendertest, lvtest.

## 12/11 기기 자동검사(smoke) 정리 · 첫 설치 멈춤 추적 장치
- smoke(scripts/android-balance-smoke.cjs)를 지금 게임에 맞춤:
  - 출석은 게임이 열어 주는 시트에서 버튼을 직접 눌러 체크(게임은 몰래 체크하지 않음).
  - 보상 카드가 이제 확인을 기다리므로 구매 전과 스와이프 전에 닫음.
  - 데스크톱 모드도 기기처럼 타이틀을 누르고 시작하며, 새로고침 뒤에도 다시 누름.
  - 스와이프 줄이 가려지면 무엇이 가리는지 에러에 적음.
- 데스크톱 smoke 전체 흐름(출석·구매·초기화·재실행·오프라인 보상) 통과.
- 첫 설치 터치 검사가 로딩에서 멈추는 원인은 기기에서만 나와 아직 모름. 게임이 부팅 단계(`__boot.stage`)와 초기 오류(`__boot.errors`)를 기록하게 하고, 검사 실패 메시지에 함께 찍히게 함. 다음 CI 실행에서 멈춘 지점이 보임.
- 회귀 통과: vntest, onbtest, rendertest, playtest, bmtest.

## 12/11 코어를 인계본과 맞춤 · 막혔던 테스트 통과 · 앱 브리지 빠진 호출 연결
- 코어: 저장소 core/src를 Codex 인계본 affa0c4 소스로 올림. 6a347cc 방전 복귀, 612a8f5 판 읽기, 9e56e81 모두 강화까지 포함된 판임을 확인함.
- d1503bf3은 jar만 있어서 화면이 쓰는 한 가지만 직접 넣음. snapshot에 `cloudSync {count, gb, gbShort}`가 생겨, 동기화 응답이 유실돼도 새 스냅샷으로 완료 여부를 판단함.
- 0446ec30 젤리 안내는 운영 기본값이 아닌 검수 후보라 넣지 않음. 앱 효과 JSON(a810fa34, 회차 note)은 저장소에 이미 반영돼 있었음.
- TuningTelemetryTest는 저장소판을 유지함. 인계본 테스트는 저장소에 없는 앱 쪽 미루 알림 이벤트 4종을 기대해서임. 코어 테스트 258개 전부 통과.
- 앱 브리지(GameBridge): 화면은 부르는데 앱에 없던 호출을 연결함. 대상은 syncPlan, syncConfirmed, syncWithUpgrade, resumeBatteryGoal, setBatteryGoal이며, 이전 APK에서는 동기화 견적·확정과 방전 목표가 기기에서 동작하지 않았음.
- synctest: lost-* 모드에서 초기화 연출 버튼을 누르게 고침.
  - reset-offer 통과: 3.2K 제안 → 견적 → 확정, 재전송 거부, 3,275 GB.
  - lost-single·lost-bundle·lost-nopanel·lost-blind 통과: 3,275 / 3,274 GB, 동기화 5회, 재전송 0.
  - files-now·files-now-bundle·files-now-error·reset-now·at-ceiling·locked 통과.
- dndtest 통과(판 읽기·방전 목표·짧은 복귀 1회 제안).
- 회귀 통과: vntest, paneltest, lvtest, costest, settingstest, onbtest, rendertest, playtest, bmtest, prestigetest.
- core-catalog.json 재생성(엔진 변경 반영).
- CI smoke에서 찾은 버그를 고침. 기기에서 스크립트가 아직 다 뜨기 전에 미루 장면이 담긴 응답이 오면 "vnTier 초기화 전 접근" 오류가 났음. 이제 장면 표가 준비될 때까지 장면을 보류했다가 넘김. vntest·onbtest·rendertest·playtest 통과.

## 12/11 한국어에 영어 새던 것 · 상점 이름 줄바꿈 · 깨진 테스트 수리
- 버그: 한국어 모드에서 번역표(core-ko)에 없는 엔진 문구를 영어로 대체해, 백업·클라우드 상점 이름이 "Notification value ×1.25"처럼 영어로 나왔다(12/11 언어 팩 작업 때 생긴 것). 엔진 원문이 한국어이므로 한국어·영어는 영어 대체를 안 하고, 다른 언어만 영어로 대체한다.
- 상점 이름 줄바꿈: 백업·클라우드 상점 이름은 " · "에서만 끊고(이름 / 효과), 끝의 숫자는 앞 단어에 붙임. "빠른 부팅 · 레벨 기준 / P −10%" 같은 어색한 끊김 없음.
- 보상 1칸: 스티커 폭을 숫자 길이에 맞춰 숫자와 이름 사이가 벌어지지 않게.
- bmtest: 구매·광고·프리미엄 뒤 보상 카드가 이제 자동으로 안 닫히므로 확인을 누르게 고침. 통과.
- prestigetest: 동기화는 초기화 3번 뒤라 초기화 경로로 다시 씀(두 번 탭 → 연출 → 결과 카드 → 버튼 → 백업 상점, 레벨 1·초기화 수 증가 확인). 통과. 동기화는 synctest가 맡음.
- 회귀: paneltest, lvtest, settingstest, vntest 통과.

## 12/11 보상 연출 최종안 게임 적용 (초기화·동기화·복귀 정산·모두 강화·보상)
- 승인 시안 "보상 연출 최종안" 5장면을 게임에 옮김. 공용 키트(`CE`, `ce*` 함수): 스티커 숫자(광택 4단 채색·빛 줄기·반짝), 뒤에만 깔리는 빛살, 링·별 터짐, 타격 정지, 줄어드는 흔들림, 모든 움직임 감속 곡선, 시안과 같은 0.66배 속도(`CE.SP`, 타격 정지는 실시간).
- 초기화/동기화: 판 줄이 깨져 떨어지거나(초기화) 구름으로 빨려 올라감(동기화, 업로드 %) → 숫자 쾅 → 세 번 펌프로 백업 아이콘/구름에 채움(구름은 보라로 서서히) → 터짐 → "완료!" → 결과 카드(잃는 것 줄긋기, 얻은 양 큰 스티커, 총량·회차) → 미루 대사 → 버튼으로 백업 상점/클라우드 상점. 옛 캔버스 연출(`drawPrestige`)은 꺼 둠(pres 항상 null).
- 새 판은 연출이 끝나고 버튼을 누를 때 떨어짐(연출 중 뒤에서 찌그러져 보이던 것 방지).
- 복귀 정산: 30분 이상 비웠고 P를 받았을 때만 시계 회전 → 숫자 쾅 → 지갑 알약으로 펌프 → 기존 정산 카드. 카드 금액도 스티커 숫자(이미 센 값은 다시 안 셈). 카드 위치를 올려 미루가 버튼을 안 가림.
- 모두 강화: 줄마다 강화 화살표가 덱 파워 상자로 날아가고 숫자가 단계적으로 오름 → ×배율 도장 → 미루 대사.
- 보상: 금액을 금색 스티커 숫자로, 확인 버튼에 빛 지나감. 3칸 이상이면 카드를 더 올려 미루가 버튼을 안 가림.
- 마지막 손질: 아무 데나 탭하면 끝 장면으로 건너뜀, 단계마다 소리·진동, 미루는 miruSay(옷·미루 끄기 따름), 모션 줄이기·저사양은 조각 수 줄이고 타격 정지 없음, 연출 중 레벨업·이어하기 목표 보류(uiModalOpen에 #cer).
- 새 키: cer_*, pr_unit_files, pr_lost_*, pr_keep_gb, miru_reset_done, miru_sync_done, miru_up_all (ko/en). QA용 `__dbg.fx('ret')`, `__dbg.fx('reward','p,gb,data')`.
- 검수(360×780): 초기화(디버그·실제 API, 225개·1번째 확인), 동기화, 복귀 정산, 모두 강화(실제 버튼), 보상 1칸/3칸, 탭 건너뛰기, 모션 줄이기, 영어. 페이지 오류 없음.
- 회귀: vntest, paneltest, lvtest, costest, settingstest 통과. synctest `reset-offer`는 결과 카드 버튼을 누르도록 고침; 지금 쓰는 시험 엔진이 초기화 응답에 syncOffer를 안 보내 제안 카드 단계에서 멈춤(엔진 쪽). prestigetest는 동기화가 "초기화 3번 후"로 잠긴 뒤로 시작 버튼이 막혀 있음(기존).

## 12/11 보상 화면 자동 닫힘 제거
- `showReward`: 7.2초(모션 줄이기 3초) 자동 닫힘을 뺐다. 보상은 뜰 때 이미 지급되므로 확인 버튼이나 배경 탭으로만 닫힌다(강화 결과와 같은 규칙).
- 검수: 9초 뒤에도 열려 있음, 배경 탭으로 닫힘, 페이지 오류 없음.

## 2026-12-11 — 언어 팩 막기 (새 언어 추가를 쉽게)
- i18n/check.py: 빌드와 명령줄이 같은 검사를 씀. 한국어가 원본, 나머지 언어는 똑같이 검사(키·{n}·한글 섞임·콘텐츠 파일·코어 문구).
- i18n/core_catalog.py → core-catalog.json: 코어가 화면에 보내는 한글 라벨 전부(51개 id + 24개 문구 + 앱 이름)를 dev 서버로 뽑아 둠. 코어 소스가 바뀌면 빌드가 다시 뽑으라고 멈춤. 오늘 영어에서 한글로 샌 5개가 이것으로 잡힘.
- lock.json(옛 번역 막기): 한국어만 바뀌고 번역이 그대로면 빌드가 멈춤. 둘 다 바꾸면 자동 갱신. 그대로 둬도 되면 check.py ok.
- check.py new <lang> <이름>: 영어를 복사해 새 언어 시작. 일본어로 시험: 설정 목록에 뜨고 화면 오류 없음(시험 후 지움).
- 화면: 빈 키는 영어 → 한국어 순으로 대체. 앱 대사·효과 문구·타이틀 로고를 언어별로(없으면 영어). 대화 한 줄 글자 수는 lang_line_chars 키로.
- 시너지 색: 언어 파일의 syn_colors를 없애고 i18n/syn-colors.json(한국어 라벨 기준)에서 빌드가 언어별로 만듦. 영어 지역 이름(Asian, SE Asia, Western, Lifestyle, Finance, Games)이 옛 표와 달라 색이 무작위로 나오던 것도 바로잡힘.
- 이 페이지 밖(안드로이드 strings.xml, 스토어 등록정보)은 아직 따로임.

## 2026-12-11 — 영어 점검 · 안 쓰는 그림 정리 · 테스트 서버 새 엔진 · 테스트 APK
- 영어: 백업 상점 Fever·SpamFilter·EnergyCap, 클라우드 QuietHours·Recharge 이름이 한글로 나와 core-en.json에 추가. Battery·DeepOverload 영어 설명이 옛날 내용이라 고침. 패스 시트 긴 각주는 잘리지 않고 줄바꿈(foot: 70자 넘으면 wrap). 메뉴 타일 "Achievements · Titles" → "Achievements".
- 남은 영어 잘림: 도전 앱 이름·도감 "Voice Recor…"(작은 칸의 말줄임, 한글도 같음) — 그대로.
- 타이틀 fx-* 6장 삭제(타이틀 v3에서 안 씀). 발주 보드 L3 "안 씀".
- 테스트 서버: 저장소 core를 core/ 단독 gradle installDist로 빌드해 씀(루트 빌드는 dl.google.com 막힘). 테스트마다 준비 단계(api/new?seed=…, cheat)를 해야 함 — 앞서 "원래 실패"라고 적은 panel·lv·vn·cos·event는 준비 단계를 빼먹은 탓이었고, 새 엔진 + 준비 단계로 모두 통과.
- dndtest만 실패: 판 읽기(chainReading)·방전 복귀(batteryRecovery) 엔진 코드(Codex 6a347cc·612a8f5)가 아직 저장소에 없음. 화면은 값이 없으면 안 띄움.

## 2026-12-11 — 보상 연출 (결정: ①A ②A ③B ④A)
- ① 레벨업 큰 화면: 옛 숫자가 떨리다 튕겨 나가고 새 숫자가 쾅(흔들림·폭죽) → 해금 줄이 하나씩 떨어지며 NEW 도장 → 미루 → 버튼. 재생 중 탭하면 끝 장면으로. 작은 띠: 숫자가 넘어가고 금색 테두리·빛줄기 한 번.
- ② 구매 카드: 아이콘이 떨어져 찌그러졌다 튐 → 카드 덜컹 + 빛살(카드 안에 잘림, 밖으로 안 나감) + 빛줄기 + "획득!" 도장(aq_stamp). 기존 major 아이콘 ::before 빛살은 이것으로 교체.
- ③ 보상 카드: 가운데 선물상자 두 번 흔들림 → 펑 → 보상이 상자에서 튀어나와 칸으로, 숫자 0부터 올라감 → 상자는 카드 위 자리로. 확인(또는 7.2초 뒤)에 아이콘이 위쪽 지갑으로 날아감.
- ④ 초기화·동기화: 연출 끝나면 결과 카드(이번 판 레벨, 얻은 양, 총 보유, N번째). 버튼을 눌러야 상점으로. 새 키 pr_*.
- 동작 줄이기 켜면 움직임 없이 최종 화면만.
- 테스트: render/play/onb/settings/frames 통과. lv·dnd·vn 일부 실패는 이전 커밋에서도 같음(지금 테스트 서버 코어가 옛것). "새 등급 kakao" 표기는 테스트용 단축 기능이 없는 앱 ID를 넘겨서 생긴 것으로, 실제 구매 경로 문제 아님.

## 2026-12-11 — 버벅임 2차 (전반 최적화)
- 판(캔버스)은 타이틀·대화창·레벨업·강화결과·팝업이 덮고 있으면 20프레임에 1번만 다시 그림 (뒤쪽 흐림 필터 재계산 방지).
- 느린 폰으로 판정되면(fxLow) 왜곡 셰이더 패스를 아예 끄고 판 해상도를 1x로 낮춤.
- 4초마다 하는 패널 새로고침은 판이 1.5초 조용하고 팝업이 없을 때만.
- 스포트라이트 깜빡임·피버 테두리 빛: 전체 화면 box-shadow 애니메이션 → 가상요소 opacity 애니메이션.
- 테스트: render/play/settings/frames 통과. panel·lv 실패는 이전 커밋에서도 같음(기존). 실기기 측정은 아직.

## 12/11 프레임 버벅임 1차

- 원인: 판 위 효과(물결·색번짐·열기)가 아주 작아도 전체 화면 GL 후처리(장면 업로드 + 왜곡 셰이더)를 켜서, 플레이 중 87% 프레임에서 GPU 풀패스가 돌았음. JS 그리기는 프레임당 약 2~3ms로 문제 아님.
- 조치: 작은 물결(세기 .03 미만)·약한 색번짐(.004 미만)·약한 열기(.3 미만)만 있을 땐 GL 패스를 끔. 큰 연쇄·돌발·피버 연출에서만 켜짐.
- 측정(헤드리스, CPU 4배 느리게): 스와이프 구간 GL 켜진 프레임 87% → 29%, 같은 시간 그린 프레임 251 → 337. 피버 73 → 147.
- QA 훅: __dbg.perf() → 프레임 수, GL 켜진 프레임, 프레임당 그리기/GL 시간, 켜진 이유.
- 실기기 미확인.

## 12/11 화면 전수 점검 반영 · 타이틀 폭죽 터짐

- 타이틀: 간판은 가운데 기준으로 기울어짐. 알림 더미는 아래로 갈수록 조금만 넓어짐(0.95배→1.05배). 펑 할 때 알림과 장식이 각자 자리에서 바깥·위로 던져져 포물선으로 사방에 튐.
- 회색 버튼을 누르면 이유가 뜸(흔들림 + "○ P 더 모아야 해요", "Lv N에 열려요", "초기화를 N번 더 하면 열려요" 등). 대상: 상점·강화·PRO·카드·부스트·백업·클라우드·조각 교환·데이터 아이템·광고·미션·업적·초기화·동기화.
- 패스 화면 "자동 정리 NaN초" 줄 삭제(자동 정리는 없앤 기능) → "최근 초당 ○ P"만.
- 일일 도전 순위: 이름 없는 사람은 "#e8a9f2" 대신 "손님 #a9f2".
- 앱 이름을 못 찾으면 내부 ID 대신 "이 앱".
- 받기: 받을 게 있는데 "받을 선물이 없어요"가 뜨던 것 수정(목록이 비었을 때만).
- 뒤로가기: 미루 대화 장면·강화 결과 팝업을 먼저 닫음(뒤 화면이 대신 닫히던 문제).
- 결정 반영: 미루가 팝업 모서리를 가리는 건 그대로(B). T1·Max·NEW 표기 유지. 미루 대기 대사는 10초 지나면 버림(40초→10초).
  출석은 자동 체크 안 함: 게임 들어오면 '매일 들르기' 화면이 열리고 직접 눌러야 받음. 강화 결과 팝업은 탭해야 닫힘(자동 닫힘 제거).

## 12/11 타이틀 루프 v3 (간판 흔들림 · 장식 복귀)

- 알림 더미: 위(앞 카드)는 좁고 아래로 갈수록 넓게(0.86배→1.14배).
- 좌우 하단 장식(말풍선 스티커 4 · 아이콘 타일 6)을 다시 넣음. 평소엔 둥실, 펑 할 때 알림과 함께 사방으로 날아감.
- 순서: 쌓임 → 펑 + 미루 깜짝 → 간판이 한쪽 못에 걸린 듯 기울며 흔들림 → 미루·간판 페이드아웃 → 간판 → 미루 → 장식 순으로 또잉 등장 → 반복(계속).
- 움직임 줄이기: 정지 목록 그대로.

## 12/11 타이틀 알림 더 깊게 · 피버 카운트다운 안 어둡게

- 타이틀 알림 쌓임: 8장까지 아래로 계단처럼 내려가 미루 허벅지 높이(화면 약 70%)까지 쌓임. 뒤 카드도 흐려지기만 하고 숨지 않음.
- 피버 마지막 3-2-1: 검은 두꺼운 테두리·그림자를 빼고 얇은 주황 테두리 + 붉은 빛만. 시작 크기 3.5배 → 1.6배. 화면을 덮어 어둡게 보이던 문제 해결.

## 12/11 타이틀 알림 쌓임 v2 · 피버 끝 카운트다운
- 타이틀: 배지가 카드에 가려지던 것 고침(배지를 카드 위로). 쌓임은 흩어진 목록 대신 한 더미로: 맨 앞 카드 한 장, 뒤로 갈수록 조금씩 작고 아래로 겹쳐 더미가 두꺼워짐. 새 카드는 위에서 톡 떨어지고 더미가 살짝 눌림. 막판엔 좌우로 떨고, 터지기 직전 부풀었다가 펑: 맨 앞 카드는 앞으로 커지며 사라지고 나머지는 위·좌우로 부채꼴로 날아감. 빛·고리는 미루가 아니라 더미 위치에서. 두 바퀴 뒤 조용한 목록으로.
- 피버: 마지막 3초 숫자를 화면 가운데 큰 반투명 숫자로(일일 도전 카운트다운 재사용, 조금 더 진하고 오래). "피버 끝" 알림은 화면 가운데에 더 크게.
- 확인: 브라우저 캡처·녹화. 피버는 디버그로 켠 상태(실제 게이지 충전 흐름은 아님). 실기기 미확인.

## 12/11 실기기 플레이 피드백 10건 (화면)
- 1 한글인데 미루 추천 버튼에 "gallery": 앱 이름을 패널(P)에서만 찾는데 패널이 아직 없을 때 id가 그대로 나갔다. 이제 이름을 모르면 패널을 한 번 불러오고, 그 사이에는 "이 앱"으로 쓴다. 기기 재현은 못 함(원인 추정).
- 2 다른 앱을 강화했는데 "잘로로 더 세졌어요": 강화 직후 버튼이 다음 추천(잘로로)으로 바뀐 뒤 대사가 그 이름을 읽었다. 누른 순간의 앱 id로 말하게 고침.
- 3 시트 위로 밀어 닫기: 목록 끝·머리·아래 손잡이에서 위로 밀면 닫히는 기능이 있었는데, 폰에서는 목록 스크롤이 손짓을 가져가 취소됐다. 그 경우 스크롤을 막아 닫히게 함. 목록 중간에서 위로 밀면 지금처럼 스크롤. 터치 에뮬레이션으로 상점·덱 확인.
- 4 안드로이드 상태바·하단 바: 앱(MainActivity)이 일부러 숨김(몰입 모드, 스와이프 시 잠깐 표시). 앱 코드라 Codex 영역, 사용자 결정 대기.
- 5 미루 3번째 터치: 말하는 미루 그림은 터치를 받지 않아 탭이 판으로 빠지고 미루가 들어갔다. 터치 대사 중에는 그림이 탭을 받아 다음 대사로 이어짐(4번째까지).
- 6 스팸 문자 다른 동작: 규칙상 밀어서 제거 + 효과(손전등 폭발 시 제거, 텔레그림 복제 차단)뿐. 규칙 변경은 코어 영역이라 답만 함.
- 7 덱 빼기·배치: 덱 칸 5개 이하면 한 줄, 그 이상은 두 줄로 고르게. 덱 앱을 누르면 가운데에 빼기 표시(최소 개수면 "최소 N개"), 한 번 더 누르면 빠짐.
- 8 이벤트 카드 교체: 칸이 꽉 차면 "장착" 대신 "교체". 칸 1개면 바로 바꾸고, 여러 개면 장착 카드에 "이 카드와 교체"가 떠서 고름(취소 가능).
- 9 모두 강화 결과: 한 줄씩 소리와 함께 나오고 새 레벨이 튐 → 덱 파워 상자가 위에서 쿵 떨어지며 흔들림·빛 → 숫자가 오르고 상승 배수가 튀어나옴. 움직임 줄이기면 바로 표시.
- 10 스팸 전화가 저절로 차단: 전화 화면에서 6초 동안 안 누르면 코드가 대신 차단을 눌렀다(에너지도 씀). 이제 12초 울리고 "부재중"으로 끝나며 판의 전화 줄은 남는다(직접 밀어 차단).
- 회귀: paneltest·cttest 통과. eventtest는 새 게임 첫 소개 대화가 전화 화면을 가려 차단 탭이 빗나감(이번 변경과 무관, 기존 테스트 순서 문제).
- 미검증: 실기기, 영어 화면.

## 12/11 테스트 APK (1회 빌드)
- 소스 SHA: `c88777cd661f262c7604a76fee5b9c5f89c470e6` (ccr-9efafd3c-bh5fdz, 137a405 포함). 현행 운영 규칙, 아마좀 실험 스위치는 이 소스에 없음(운영 효과만).
- Android test build 수동 실행 1회: run 48726674070, debug(코어 테스트·lint·assembleDebug) 성공, 아티팩트 `notification-cleaner-debug`(약 44.8MB, 2일 보관).

## 12/11 그래픽·이펙트 오디트 (APK 전)
- 범위: 부팅·타이틀 반복 연출, 판(실제 밀기 4회, 연쇄 중 3프레임씩), 피버·레벨업·칩·새 등급·초기화·동기화 연출, 돌발 6종(훈련·크래시·전화·배터리·복권·방해 금지), 메뉴, 시트 17종. 360×780, 2배 해상도, 한국어, Lv126 저장(reset-offer fixture). 61장 원본 크기로 확인.
- 고침: 시트를 처음 열 때 미루 한마디(예: 받기 "선물은 여기 다 모여요!")가 시트를 닫거나 다른 시트로 바꿔도 3.8초 동안 남아 다음 시트(초기화·백업 등) 위 버튼을 가렸다. 이제 그 한마디는 연 시트에만 붙고, 시트가 닫히거나 바뀌면 같이 들어간다(그 뒤 다른 대사는 건드리지 않음).
- 문제 아님으로 본 것: 새 등급 팝업 아이콘 빈칸·"kakao" 글자(디버그 기본값이 없는 앱 id), 레벨업 NaN(검사 스크립트가 잘못 호출). 실제 흐름은 기존 lvtest·bmtest 범위.
- 회귀: onbtest, paneltest 통과.
- 미검증: 영어 전 화면 재캡처(이번엔 한국어만), 실기기.

## 12/11 쿠키크러쉬 안내 burst 기록을 코어 기준으로
- `app_cue_result.burst`: `matchIds` 두 줄이 정확히 서로 합쳐진 `merged`(from·into.id가 그 두 줄)가 있고, 그 합체의 `into.id` 줄이 같은 밀기에서 `burst`했을 때만 true. 같은 밀기의 다른 연쇄 폭발, 다른 줄이 끼어든 합체, 합쳐져 사라진 줄 쪽 id는 세지 않는다. followed는 그대로(`nextId` 줄을 밀었는지).
- 검수: jellytest follow(실제 2번 밀기: merged [3→1], burst 1 → true), 만든 beats 8가지(한 밀기 여러 연쇄 포함) 판정, other(false) 통과.

## 12/11 쿠키크러쉬 기존 연쇄 수 안내 (JellyGuide 검수 후보, 코어 0446ec30 인계)
- 코어: 인계 jvm-core와 `fixtures/jelly-guide.json`, `--app-effects=JellyGuide`. 운영 기본값과 별개인 검수 후보다.
- 화면: 밀기 응답 beats의 row 없는 `appSetup`(`nextId`, `matchIds`)을 받으면 `matchIds` 두 줄만 기존 판 읽기 강조 스타일(같은 노란 테두리)로 켠다. `nextId` 줄은 켜지 않는다. 새 연출 없음. 자동 밀기, 줄 변경 없음.
  - 다음 입력(어떤 줄이든), 판 교체(밀기 수가 바뀌거나 줄이 사라짐)에서 꺼진다.
  - 우선순위: 방전 복귀 목표 줄 > 판 읽기 단서(`chainReading`) > 이 안내. 온보딩·시트·대화·연출·손가락 안내 중에는 그리지 않는다. 켜진 뒤 시트 등이 덮으면 그 안내는 다시 켜지지 않는다.
  - 동작 줄이기: 판 읽기 단서와 같이 깜빡임 없이 고정 밝기.
- 기록(판 읽기와 구분, source=`game_jelly`):
  - `app_cue_shown {source, at_swipe}`: 실제로 그려진 첫 프레임에 한 번.
  - `app_cue_result {source, followed, burst}`: 보인 안내 바로 다음 밀기에서. followed는 `nextId` 줄을 밀었는지, burst는 그 밀기에 안내한 줄끼리 `merged`가 있고 그 줄이 `burst`했는지.
- 검수(`jellytest.js <out> <mode>`, 모드마다 서버를 fixture로 다시 띄움, 실제 포인터 밀기):
  - follow: 6번 밀기 → beat `{"t":"appSetup","app":"game_jelly","nextId":2,"matchIds":[1,3]}`(evidence와 같음) → 1·3만 켜짐 → shown 1회 → 2번 밀기 → swiped, merged, burst, spawn, spawn, chainEnd, spawned(evidence `followBeats`와 같음) → result followed·burst true, 안내 꺼짐. 통과.
  - other: 켜진 뒤 5번 밀기 → 꺼짐, result followed·burst false. 통과.
  - sheet: 켜진 뒤 상점 시트 → 안 그림, 닫은 뒤에도 다시 안 켜짐. 통과.
  - reduce: 동작 줄이기에서 1.5초 동안 강조 선 색이 한 값(0.9). 대조로 동작 줄이기를 끄면 30개 값으로 깜빡임. 통과.
  - 회귀: dndtest(판 읽기·방전 목표) 같은 코어로 통과.
- 미검증: 실기기, Android 컴파일·CI·패키징.

## 12/11 동기화 응답 유실 확인 · 모모모·에어방앤방 문구 (코어 d1503bf3 인계)
- 코어: 인계 jvm-core(d1503bf3) 실행 파일과 `fixtures/reset-offer.json`(GB 75, 동기화 4회)으로 검수. 이전 직접 만든 저장 대신 이 fixture를 쓴다.
- `syncGo`: 확정 직전 동기화 횟수를 `snapshot().cloudSync.count`로 기억한다(없으면 패널 값). 응답을 잃으면 견적 카드를 닫아 잠금을 풀고, 새 스냅샷의 `cloudSync.count`로 완료 여부를 판단한다. 스냅샷을 못 읽으면 패널로 판단하고, 둘 다 실패하면 "결과를 확인하지 못했어요. 잠시 뒤 동기화 화면에서 GB와 동기화 횟수를 확인해 주세요."만 띄운다(성공·실패로 단정하지 않음). 자동 재전송 없음.
- 검수(synctest.js `lost-single|lost-bundle|lost-nopanel|lost-blind`, 각 회 새 fixture, 초기화 → 제안 → 견적 → 확정 요청은 서버까지 보내고 응답만 버림):
  - lost-single: 완료 안내, 확정 요청 1회, 동기화 4→5, GB 75→3,275. 통과.
  - lost-bundle(ko, en 다크): Compression 선택, 완료 안내, 요청 1회, 동기화 4→5, GB 3,274, 압축 백업 Lv1. 통과.
  - lost-nopanel: 패널 조회 실패에도 새 스냅샷으로 완료 안내. 통과.
  - lost-blind(ko·en): 스냅샷·패널 모두 실패 → "확인 필요"만, 완료 문구 없음(서버는 실제로 5회·3,275). 통과.
  - 회귀(같은 코어): reset-offer, files-now, 묶음, files-now-error(다크), reset-now, at-ceiling, locked, batqa, dndtest 통과.
- 앱 고유효과: `app-effects-run-note.patch` 그대로 적용(모모모·에어방앤방 note만). 정보 카드 한·영 "(회차마다 UTC 하루 1회)" / "(per run, once per UTC day)" 확인. 상점 한 줄은 note를 싣지 않아 그대로.
- 미검증: 실기기, Android 컴파일·CI·패키징.

## 12/10 초기화 직후 동기화 제안 · 확인 실패 처리 · 앱 고유효과 a810fa34
- 초기화 직후: 공장 초기화 응답의 `syncOffer.gb`가 양수면, 연출 뒤 열리는 백업 상점 맨 위에 "지금 동기화하면 GB를 받아요" 카드(받을 GB, "동기화 견적 보기"/"나중에")를 띄운다. 누르면 초기화·동기화 시트로 가서 `syncPlan`으로 새 견적을 받고, 기존 견적 카드에서 한 번 더 확인해야 지급된다. 제안 자체는 아무것도 지급하지 않는다.
- `syncGo` 예외(응답 없음): 견적 카드를 닫아 잠금을 풀고, `snapshot`·`panel`을 다시 읽는다. 동기화 횟수가 늘었으면 "이미 끝났어요", 아니면 "동기화되지 않았으니 다시 확인해 주세요"를 띄운다. 다시 보내지 않으며, 지급은 사용자가 새 견적을 다시 확인할 때만 나간다.
- 검수(synctest.js 모드 추가 `reset-offer`, `files-now-error`, 마지막 인자 `dark`):
  - reset-offer(ko·en 다크): 초기화 응답 syncOffer 3200(3.2K) → 카드 표시, 이때 GB 75→75·동기화 횟수 그대로. 견적 보기 → paidGb 3200(제안과 같음), 아직 GB 75. 확인 → 영수증 paid 3200, GB 3275. 같은 견적 재전송 ok:false. 통과.
    - 시작 저장은 인계 fixture에 없어 코어 테스트 `paidFactoryResetOffersNewlyOpenedSyncWithoutTakingIt`의 상태를 현재 시각으로 만들어 썼다(스크래치, 저장소에 안 넣음). 코어 쪽에 이 경우의 fixture가 있으면 좋겠다.
  - files-now-error(ko·en 다크): syncConfirmed를 네트워크 오류로 한 번 막음 → 안내 토스트, 견적 카드 닫힘, 동기화 버튼 다시 눌림, GB 0→0, 확정 요청 1회(재전송 없음). 새 견적 확인 → GB 200. 통과.
  - 기존 모드(files-now, 묶음, reset-now, at-ceiling, locked)·batqa·dndtest 다시 통과.
  - 다크 모드: 이 화면들은 `@media all`로 밝은 테마 고정이라 시스템 다크에서도 모양이 같다(깨짐 없음 확인).
- 앱 고유효과: 인계 패치 `app-effects-a810fa34.patch`가 화면 브랜치 파일에 그대로 적용됐다(화면 쪽 별도 변경 없음, 결과가 a810fa34 파일과 바이트 단위로 같음). 바뀐 앱 29개.
  - 앱 정보 카드가 i18n 한 줄(`fx_*`)을 우선해 옛 문구(예: 설정 "자동 정리 0.3초 빨라짐")가 보였다. 정보 카드는 이제 원본(when/then/note 3줄)을 먼저 보여 주고, 원본이 없을 때만 한 줄을 쓴다. 상점 목록 한 줄 `fx_*`도 바뀐 29개 앱을 새 규칙에 맞게 한·영으로 고쳤다.
  - 확인(360px, 한·영): 설정 "덱에 넣고 합치면 / 피버 게이지 +0.05%p", 아마좀 "이 앱이 폭발할 때마다 / 이 앱 가격의 0.2% 적립 / (후기에는 최근 수입 2분치)", 쥐메일 "정산 연쇄 번호 2 이상 / 이 앱 폭발 가치 +50%"(영어도 원본과 같음).
- 미검증: 실기기, Android 컴파일·CI·패키징.

## 12/10 동기화 확인: 지금 GB와 파일 투자 비교 (코어 affa0c4 인계)
- 코어: 인계받은 jvm-core-affa0c4로 서빙. 시작 저장은 인계 fixtures 4개(files-now, reset-now, at-ceiling, locked).
- 화면(`game.tpl.html`): 동기화 타일의 첫 탭이 `syncPlan`을 읽고(읽는 동안 버튼 잠금), 두 번째 확인을 견적 카드 안에서 받는다.
  - **지금 동기화**: 받는 GB(`paidGbShort`), 동기화 뒤 GB(`gbAfterSyncShort`), 사라지는 것(`resetLayer` P·백업파일·백업 강화 단계·레벨). `atCycleCeiling:true` 또는 `maxAdditionalGbThisCycle:"0"`일 때만 "이번 회차 GB는 더 오르지 않아요". 양수 상한은 표시하지 않는다.
  - 영구 강화는 `canBuyAfter`인 것만, 이번에 열린 것(`!canBuyNow`) 먼저 2개 + "N개 더 보기". 효과는 `effects` 전→후(ms는 초·분·시간, ‰·10배수는 ×), `effectUnavailable`이면 효과 줄 없음. 하나 고르면 버튼이 "동기화 + 강화 (N GB)"가 되고 `syncWithUpgrade`(quoteId·run·id·rankAfter·paidGb·gbAfterSync·costGb, 십진 문자열 그대로), 안 고르면 `syncConfirmed({quoteId})`.
  - **파일 쓰고 한 판 더**: 가진 파일과 `backupInvestmentsNow` 3개 + 외 N개. "백업 상점 열기"는 상점만 열고, "판으로 돌아가기"는 시트를 닫는다. 돈·초기화 없음.
  - **지금 초기화하고 파일 받기**: `canResetForFilesNow:true`이고 `backupAlternative`가 있을 때만. 받는 파일·합계·`newlyAffordable`, `canSyncAfterReset`이 false면 "초기화 직후에는 바로 동기화할 수 없어요". 버튼은 공장 초기화 버튼으로 스크롤해 강조만 한다(기존 두 번 탭 그대로).
  - `ok:false` 견적이면 확인 카드 없이 토스트. `sync_requote`면 안내 후 새 견적을 다시 읽어 새 확인을 받는다(자동 재시도·구형 `sync` 없음). 성공 때만 기존 동기화 연출, 묶음 구매면 `prestigeReceipt.cloudUpgrade`로 "구매 · 남은 GB" 토스트.
  - 문구는 ko/en `sp_*`, `sx_*` 키. QA 훅 `window.__sync`.
- 검수 `tools/game-page/synctest.js <outDir> <mode> [lang]`(저장마다 서버 재시작), 360px:
  - files-now(ko): 동기화 가능, 파일 투자 10개 중 3개 표시, 초기화 카드 없음. 상점 버튼 뒤 GB·파일·초기화·동기화 횟수 그대로. 견적을 연 뒤 `upgrade?app=alarm` → 첫 확인 `sync_requote`, 진행 그대로, 새 quoteId로 다시 확인 → GB 0→200(견적과 같음). 같은 견적 재전송 ok:false, GB 그대로. 통과.
  - files-now 묶음: Compression(1 GB) 선택 → paid 200, cloudUpgrade costGb 1·gbLeft 199, 지갑 199 = gbAfterSync−costGb. 통과.
  - reset-now(ko·en): 초기화 카드(+2.53B 파일, 새로 살 수 있는 3개, 바로 동기화 불가 안내). 초기화로 가기 뒤 초기화 횟수·파일 그대로, reset 요청 없음. 통과.
  - at-ceiling(ko·en): 상한 안내 표시, paid 800. 통과.
  - locked: 동기화 버튼 잠김, 강제로 견적을 열어도 ok:false → 확인 버튼·확정 요청 없음. 통과.
  - 회귀: batqa·dndtest 통과(같은 코어).
- 미검증: 다크 모드, 초기화 직후 `syncOffer`로 들어오는 경로(이번 범위는 동기화 타일), 실기기·Android 컴파일·CI·패키징.

## 12/10 방전 복귀 검수 판 4개 · 판 읽기 결과 대조 (코어 976b23f9 인계)
- 코어: 인계받은 dnd-battery-return-qa JVM 코어로 현재 화면 에셋을 서빙해 검수했다. 화면 커밋은 이 항목과 같은 커밋(ccr-9efafd3c-bh5fdz).
- 검수 스크립트 `tools/game-page/batqa.js <outDir> [port]`: `/api/batteryReturnFixture?kind=`로 판을 깔고, 짧은 복귀(visibilitychange)로 목표를 받은 뒤 실제 포인터로 민다.
  - locked: 코어 목표 music(메롱), canBuy false, 잠금 Lv12. 미루 말 "메롱까지 가 봐요." → "Lv12에 열려요.", 방전 카드 "Lv12에 열려요 · 159K P 더 벌기"(살 수 있음 표시 없음). 카드 목표 버튼 → 상점이 열리고 메롱 줄이 가운데 강조, 버튼은 "잠김". 통과.
  - purchase_in_one: 22번 줄만 강조 → 밀면 손전등 canBuy true, 미루가 "손전등, 이제 살 수 있어요!"와 상점 버튼을 다시 띄움. 통과.
  - burst: 21번 줄만 강조 → 밀면 즉시 폭발 1회. 통과.
  - setup: 22번 줄만 강조 → 밀면 강조 꺼짐(다음 수는 직접 고름), 코어 힌트 21번을 밀면 즉시 폭발. 통과.
- paneltest(시드 5·Lv25): 이 코어로 통과. 화면 쪽 수정 없음(초기 상태·열린 시트·구매 버튼 선택자 그대로).
- costest: 교환소 기본 탭이 시즌이라 `[data-cbtab="classic"]`을 먼저 누르게 고쳤다. mint_shade·paper_card·lime_chain 구매·장착, 코어 장착 상태 일치. 통과.
- `chain_cue_result.guided`: 마지막으로 보인 단서의 run·atSwipe·matchIds를 저장하고, 결과가 온 스와이프 직전 상태(같은 run, atSwipe가 그 스와이프 번호, matchIds 순서까지 같음)와 맞을 때만 true. 다른 판·이전 판에서 보인 단서는 안 섞인다. dndtest(시드 4) 통과: guided completed 기록됨, 다른 줄·시트 뒤 단서 꺼짐.
- 같은 날 화면: 전신 그림 확대 상한(기기 화소 기준 1.1배)과 빌드 크기 검사(`build.py`, 대화 컷 960x1536·타이틀 1774px 이상), `sharptest.js`(DPR 3.5 / 2.625 / 3에서 1.10배 이하) 추가.
- 미검증: 실제 기기, 영어·다크 모드에서 batqa. Android 컴파일·CI·패키징은 하지 않았다.

## 12/10 계절 의상 숨김 · 안 쓰는 SD 정리
- 계절 의상 4벌은 스킨 출시 때 새로 낸다. 그때까지 화면에서 숨긴다: `build.py`의 `OUTFITS_LIVE = False`면 `img/title-outfit/` 20장을 앱에 넣지 않고 `TITLE_SKINS.outfits`도 빈다. 꾸미기 모음에서 "미루 복장" 묶음이 빠지고, 교환소는 `miru_outfit_*` 상품을 목록에서 거른다(그림이 실린 의상만 보임). 코어 상품·가격은 그대로다. 입고 있던 의상은 기본 타이틀·기본 SD로 보인다(`outfitUrl`이 빈 값).
- 어디서도 안 쓰는 SD 34장(a06 a12 b05 b07 b12 c01 c02 c05 c09 d03 d05~d10 e01~e16 g03 g08)을 지웠다. 코어·문구 JSON·템플릿 어디에도 id가 없다. 깃 기록에는 남는다. `art_map.py`가 줄을 넘겨 쓰는 경우(b06)도 잡게 고쳤고 ART-MAP을 다시 만들었다(안 쓰는 SD 없음).
- 테스트: dndtest, onbtest, vntest 통과. 교환소 네 탭에 의상·깨진 그림 없음(360px 확인). costest는 이 변경 전 템플릿으로도 같은 곳(`mint_shade` 구매 버튼 없음, 시즌 탭이 먼저 열림)에서 실패한다. 원래 있던 실패다.

## 12/10 새 미루 그림 합침 (ccr-miru-live-pilot)
- 이 브랜치에 새 타이틀(`title_v3`)과 새 대화 컷 21장이 없어 옛 그림이 떴다. 그림 브랜치를 합쳤다.
- 그림 브랜치의 04357e2가 Live2D 코드를 지우면서 CSS 994줄(잠금 화면·시트·레벨업 등)까지 지웠던 것을 이 병합에서 되살렸다. 합친 뒤 템플릿 차이는 타이틀 그림 줄 3줄뿐이다.
- 테스트: dndtest, onbtest, vntest 통과. 360px 타이틀·대화 장면에 새 그림 확인.
- 남은 옛 그림: 계절 의상 4벌(`img/title-outfit/`, 20장). 스킨 출시 때 새로 뽑기로 했다.

## 12/10 방전 복귀 목표 · 판 읽기 단서 (코어 6a347cc · 612a8f5 인계)
- 방전 카드: `batteryRecovery.goal`을 "다음 목표 앱" 줄로 보여 준다(아이콘·이름·`지금 살 수 있어요` / `Lv{n}에 열려요 · {remainingRunPShort} P 더 벌기` / `{remainingPShort} P 남았어요`). 누르면 상점의 그 앱 줄로 가서 강조(`focusShopApp`, 목표 칩과 같은 함수). "목표 지우기"는 `api('setBatteryGoal')`를 `app` 없이 부른다.
- 복귀: `offline` 응답의 `resumeGoal`, 정산이 없는 전경 진입은 `resumeBatteryGoal()`을 한 번 읽어 미루가 한 번만 말한다. 복귀 카드·대화 장면·시트가 떠 있으면 닫힐 때까지 최대 60초 기다린다. 같은 판(밀기 횟수 그대로)에서 다시 들어와도 반복하지 않는다. 바로 살 수 있으면 미루 버튼 "상점에서 보기", 보상부터면 "보상 받기", 잠긴 앱·모자란 P는 상점의 그 줄로 안내한다. `move`가 `purchase_in_one`·`burst`·`setup`이고 `atSwipe`·`rowId`가 지금 판과 맞으면 그 한 줄만 판에서 강조한다(두 번째 수는 안 보여 줌). 그 밀기 응답에서 `goal.canBuy`가 되면 상점 안내로 다시 잇는다.
- 판 읽기: `chainReading` `first`는 `firstId` 한 줄, `prepared`는 `matchIds` 두 줄만 금색 테두리로 강조한다(동작 줄이기면 깜빡임 없음). 온보딩·시트·대화·밀기 연출·초기화 연출 중에는 안 그리고, 손가락 안내가 떠 있으면 끝날 때까지 기다린다. 한 번 보인 단서는 시트·대화가 덮으면 다시 안 보인다. 다른 줄을 밀면 코어가 단서를 지우고 화면도 지운다. 복귀 목표의 한 줄이 있으면 그것만 그린다. 단서가 떠 있는 동안 기존 대기 손가락 힌트는 숨긴다.
- 새 분석 이벤트(이름·페이로드만, 브라우저는 `window.__trk`): `chain_cue_shown {phase, run, at_swipe}`(실제로 그린 때만), `chain_cue_result {kind: prepared|completed, guided}`(`guided`=바로 앞 단계 단서를 화면에 그렸는지. 안내 없이 만든 연쇄는 false), `battery_goal_cue {app, can_buy, locked, move, next}`, `battery_goal_move {app, move, followed, can_buy}`, `battery_goal_open {app}`, `battery_goal_clear {ok}`.
- 테스트: 새 `dndtest.js`(실제 포인터 밀기, seed 4) 통과 — 무폭발 2회 → 첫 줄만 강조 → 그 줄 밀기 → 두 앱만 강조 → 가운데 줄 밀기 → `completed`·`guided:true` / 방전 → 카드에 손전등 → 상점 줄 강조 / 짧은 복귀 두 번에 안내 1회 / 미루 버튼으로 구매 → 목표 지워짐 / 단서 중 시트 열고 닫으면 다시 안 뜸, 다른 줄 밀면 강조 사라짐. onbtest, ftuetest, vntest 통과. 한·영 360px, 동작 줄이기 방전 카드 확인(테마는 현재 라이트만).
- 실패(기존): paneltest가 `#sheet-b [data-act="buy"]:not([disabled])` 대기에서 멈춘다. 98862f7 그대로 빌드해도 같은 곳에서 멈춰 이번 변경과 무관하다(새 코어의 첫 판 경제 차이로 보임).
- 확인 못 함: 잠긴 앱 목표(`unlock`)와 `purchase_in_one`·`burst`·`setup` 복귀 한 수는 이번 시드에서 코어가 만들지 않아 화면 코드만 있고 브라우저 증거는 없다.
- 통합 때 필요: 코어 `6a347cc`·`612a8f5`(이 브랜치 코어에는 아직 없음, 패치 충돌로 별도 JVM에서 검수). Android 브리지에 `resumeBatteryGoal`·`setBatteryGoal(appId, now)` 전달, 호스트 `takeOffline` 결과에 `resumeGoal` 유지.

## 12/4 타이틀 방향 확정 (사용자)
- 기본 타이틀은 시안 5차 타이틀 v3(잠금 화면 · 알림 묶음 · 가운데 전신 미르 · 밀어서 시작)에 꾸밈을 더한 안. 시안 `docs/design/title-v3plus.html`(움직이는 페이지). 잠시 검토한 "예전 키아트 유지"안(`cosmetics/title-mock-keyart.png`)은 쓰지 않음.
- 꾸미기 타이틀 배경은 같은 v3 틀에서 배경만 바꾸고 가운데 미르를 장착 복장으로.
## 12/4 꾸미기 복장 반입 · 배경 재발주 · 검수 추가
- 복장 4종 원본 `docs/design/cosmetics/outfit/alli_outfit_*.png`, 전신·종아리 컷 `outfit/f/<k>_title|talk(.webp, -calf.webp)` (`slice_tachie.py --up`), SD 12컷 `docs/design/ui-assets/cos-outfit-sd/` → `outfit/sd/*.webp` 480. 게임 연결은 주도 세션 몫(카탈로그 판매 등록 전).
- 타이틀 배경 4장은 블록 스케치 참고 이미지 때문에 결과가 나빠 참고 없이 설명·화풍만으로 재발주. 복장 참고 이미지(자세·크기)는 유지.
- 검수 추가(사용자 지적): 온보딩 강조 단계에서 전신 일러스트가 대화 상자 왼쪽 안에 작게 끼어 이름표를 가림 / 옛 타이틀(키아트·TAP TO START)이 게임 위에 반투명으로 남는 장면 있음(`?notitle&novn&onb=next`).

## 12/4 lead 978883c 검수 (온보딩 v3 · 한 줄 버튼)
- 통과: onbtest, vntest, pacetest, lvtest, cttest, ftuetest. 360×800 한국어 단계별 캡처로 인사 → HUD 3장 → 판 → 다음 행동 → 도크 5장 → 강조 줄 밀기 → 칭찬 → 전환 → 60초 뒤 레벨업 카드 → 첫 해금 → 마무리까지 끊김 없이 이어지는 것 확인.
- 실패: paneltest. 다음 행동 버튼이 판 위 y≈160~200에 상시 떠 있어 거기서 시작한 아래로 끌기가 알림창을 열지 못함(68143b8에서는 같은 동작이 열림).
- 화면 문제: 360px 레벨업 카드에서 해금 5개일 때 SD 미르가 "좋아요" 버튼을 가림 / 온보딩 끝의 보상 손가락·SD 한 줄이 열린 시트 위에 남음 / "같은 앱끼리 합쳐짐" 알림이 다음 행동 버튼을 덮음 / 영어 cta_claim_n 단수형("Claim 1 rewards").
- 확인 필요: 패스 구매 버튼의 가격 + "30일 · 하루 ₩" 두 줄은 한 줄 규칙 예외로 둘지.

## 12/4 꾸미기 8종 그림 발주
- 발주 보드 대기 9건(우선 3): 타이틀 배경 4장(1080×1920, 위 30%·가운데 아래 캐릭터 자리 비움), 복장 4종 전신 2컷씩(타이틀 정면·대화 기본 F0 자세), 복장 SD 1장(4복장 × 말하기·도크 쉬기·졸기).
- 근거: `docs/balance/season-cosmetics-catalog-draft.md` §2 품목 메모, §5 결과물 표. 썸네일은 받은 뒤 원본에서 크롭.
- 받으면 저장 위치: `docs/design/cosmetics/title-bg/`, `docs/design/cosmetics/outfit/`.

## 12/4 lead c7cee08 인계 반영 · S5·S7 · 구매 감사 A
- 대화 등급: `alliScenes[].tier` full만 전신 장면 대기열, sd는 구석 SD 한 줄(같은 응답에서 첫 줄 하나만, 40초 안에 못 띄우면 버림), merged는 수령 표시만. `tier` 없는 응답은 §4 표를 화면 안에 둔 기본표로 분기. 기기 `vnQ`는 불러올 때 전신 키만 남김. SD 그림은 G 스티커가 더 맞는 키(unlock_deck g07, unlock_book g09, unlock_reset g05, unlock_cloud g06, purchase_thanks d12)를 화면에서 우선 사용(lead에 `art` 갱신 요청).
- 구매 감사 A안: purchase_thanks SD 한 줄은 완료 카드가 떠 있어도 바로 옆에서 말함. f23 전신 장면은 쓰지 않음.
- S5: 대사 사이엔 도크 오른쪽 위 58px 동그라미(g11, 90초 무조작이면 g12). 다음 행동 제안이 있으면 빨간 점, 누르면 제안, 없으면 한마디. 말하는 동안·시트·팝업 중엔 숨김.
- S7: 받기함 빈 화면 g02(+ 다음 행동이 있으면 "다음 할 일"), 앱 상점에 살 앱이 없으면 g09 + 다음 앱 레벨(또는 초기화 필요) + "강화하러 가기", 덱 이벤트 카드 칸이 비면 g01 + "카드 고르기"(카드 목록으로 스크롤).
- 초기화가 처음 가능해진 뒤 초기화 시트를 처음 열면 f52 전신 설명 한 번(`screen:reset_intro`, `alli_reset_intro`). QA `?novn`이면 생략.
- 테스트: vntest(등급 3종·대기열 정리 추가), pacetest, lvtest, cttest, paneltest, ftuetest 통과.

## 12/4 시안 5차 · 그림 추가 발주
- 시안 5차 갤러리: 실제 게임 캡처(로딩·타이틀 낮, 처음 시작 대화 4장, 레벨업 전체·금색 띠 2종, 구매 감사 A/B, 대화 장면, S5~S7 시안). 캡처용 QA 훅 `window.__scene(key)`, `window.__vnClear()`.
- S7 빈 화면 짝: 받기함 d11, 앱 상점 다 모음 b09, 덱 빈칸 a08. S5 제안은 "평소엔 도크 위 동그라미, 말할 땐 지금처럼 튀어나옴"(아직 게임엔 안 넣음).
- 발주 보드에 SD G 시트 12칸(화면 소품, 도크 쉬기·졸기)과 F5 2컷(선물 건네기, 리셋 버튼 설명) 추가.
- 마스코트 이름을 '알리'에서 '미르'로 바꾸기로 함. lead 다음 보고를 받은 뒤 lead 작업으로 넘김(화면 세션은 아직 손대지 않음).

## 12/4 lead 778fe0b·2ee3c63 인계 반영
- 첫 10분 전용 레벨업 화면은 Lv5·10·15를 실제로 넘을 때만(`lvBig`). 공유 60초 간격의 남은 시간은 기기(`paceLeft`)에 5초마다 남겨 재실행 뒤에도 이어 셈. 전용 화면이 30초 넘게 기다리면 금색 배너를 먼저 띄우고 카드는 간격이 끝난 뒤. `pacetest.js`에 재실행 확인 추가.

## 12/4 첫 10분 표시 상한 (lead closed-test-opening-presentation.md §3 적용)
- 설치 첫 밀기 뒤 조작 가능 600초: 알리 대화 최대 3장, 우선 `tutorial_done`·`unlock_event_cards`·`unlock_fever`. 나머지는 기기 대기열에 두었다가 10분 뒤 이어서.
- 레벨업 전용 화면은 첫 10분엔 Lv5·10·15 통과 때만. 그 사이 해금은 금색 배너에 "새로 열림: ○○ · ○○ +n"으로 보여 줌. 10분 뒤엔 해금 있음 또는 5단위.
- 대화와 전용 레벨업 화면은 조작 가능 60초 간격을 공유하고, 기다리는 동안 온 레벨업은 한 장으로 합침. `claimables[].offerN` 연결. 테스트 `pacetest.js`(QA `?nopace`로 끔).

## 12/4 비공개 테스트 화면 연결 (lead 4fb5f1d·5057d8c 인계분)
- 대화 신호 저장: `GameBridge.callLocked`가 `alliScenes`가 들어 있는 응답이면 화면에 넘기기 전에 `save()`로 디스크에 쓴다(스냅샷 포함). 오프라인 정산·Play 지급·주간 보상은 원래 바로 저장한다. 화면도 받은 뒤 아직 못 보여 준 장면을 기기(localStorage `vnQ`)에 따로 남겨 다시 켜면 이어서 보여 준다.
- 대화 장면: `#vn` 전신 알리 + 넓은 대사창. lines-v2 `scene=full` 51키, 컷 자리는 persona.md 표(중 기본, 우 f11·f26·f34·f35, 좌 f14·f32·f46). 같은 id 한 번, 도전 판·시트·패널·팝업 중엔 기다림. `tutorial_*`는 첫 안내가 판 위에서 이미 하므로 수령만 표시(`tutorial_done`만 장면). 대사창을 누르면 다음 장, 건너뛰기 있음. 테스트 `vntest.js`(다시 켜도 반복 없음·대기열 유지). 예전 화면 테스트는 `?novn`.
- 레벨업 v3: 응답 최상위 `levelUp`을 합쳐 판이 쉴 때 `#l3` 한 장. 열린 항목이 있거나 5단위를 넘을 때만 전용 화면, 나머지는 기존 작은 알림. 이름·설명은 levelup-unlocks.json 334키를 locale에 넣음. `rewards`는 비어 있어 칸을 그리지 않음. 이정표 대화는 카드를 닫은 뒤. 테스트 `lvtest.js`.
- 계측 20종: 공통 필드(ct_version·ct_cohort·session_id·전경·조작 가능 시계·level·energy·wallet_log10·prev_action·next_kind·mode)를 붙여 보냄. 조작 가능 시계는 백그라운드·밀기 연출·대화 장면·레벨업 화면에서 멈춤. `ct_cohort`는 Android `info().version`(앞에 v), 브라우저는 dev. 기존 `purchase_granted`는 네이티브 그대로. 표본: 첫 10분 chain 전수, 이후 5%. 테스트 `cttest.js`.
- 대사집 lines-v2 82줄을 ko/en에 반영(바뀐 26줄 포함).

## 지금 하는 일
- 승인 시안(https://claude.ai/artifact/KBjRbNH7BaHwRSvwc1VwTa) A~G 구현 완료: a39dec0, e1238f0, 3abfcf1, 이 커밋. 원칙은 docs/design/vfx-principles.md.
- 주도 세션 코어(91b5367)와 합침: fever·deckPower·deckPreview·incomeScore·state.deckApps 연결됨. buy equip=1은 코어 결과(replaced)를 씀.
- 남은 화면 일: 기타 UX 전수 점검. APK는 아래 코어 요청(광고 1회성, 가이드 중 에너지)이 들어온 뒤 한 번 굽는다.
## 상대에게 요청 (주도 세션) — 과부하 흔적 12/2
- [ ] 과부하가 피버로 바뀌었는데 코어 데이터에 예전 말이 남아 있다: 업적 '알림 해일'(과부하 파동 9단까지), 강화 화면 보조 강화 '과부하 깊이'(과부하 파동이 더 깊이 쓸어 가요). 피버에 맞는 업적·강화로 바꾸거나 없애라. 피버 강화(시간·배율)가 들어갈 자리도 여기와 겹치는지 정리하라.

## 상대에게 요청 (주도 세션) — 성장 구조 v3 12/2 (최우선)
- [ ] docs/balance/progression-v3-brief.md를 기준으로 강화·환생·해금을 다시 설계하고 검증 하니스(balance_goals.json·balance-progress.txt·init_sim.sh, 불변식 6개)를 만들어라. 지시서 4절 순서대로.
- [ ] 방해(스팸·전화·경고) 초반 완화와 '스팸 필터'·'방해 차단' 강화, 피버 중 스팸 보상(지시서 2절 표).
- [ ] 과부하 흔적(업적 '알림 해일', 보조 강화 '과부하 깊이') 정리, 피버 강화는 잘게+10단계 계단.
- [ ] 조각 교환소 시즌 1은 대표 3개만 공개(전설 폭발·희귀 배경·일반 소리), 나머지는 '다음 주 공개'로. 화면은 공개 여부 필드를 받아 실루엣으로 그린다.
- [ ] 화면은 adOfferAvailable을 연결했다(1b9eb68). 통합 Android CI·테스트 APK는 화면의 다음 커밋(타격감 이식·교환소·초기화 화면) 뒤 한 번만 구워라.

## 화면 세션이 대신 한 코어 수정 12/2 (사용자 지시: 주도 세션은 v2 개편 1~7을 마무리, 그 뒤 일은 화면 세션이 함)
- `Engine.offlineBonus`: 광고 창(`adLeftMs`)을 0으로 고정. 광고를 봐도 이후 정산이 오르지 않는다. 패스·울트라는 그대로.
- `WebSession.watchAd(OfflineDouble)`: 지금 정산액의 +70%(`adWatchOfflinePermille - 1000`)만 더 준다. 예전엔 정산액을 한 번 더(+100%) 줬다. 카드 문구 '+70%'와 맞춘 것.
- `WebSession.swipe`: 첫 회차(초기화·동기화 0회)의 처음 `rules.firstRunFreeSwipes`(60)번 밀기는 에너지를 줄이지 않는다. 피버 게이지는 그대로 찬다(엔진 `freeSwipes`는 게이지를 안 채워서 쓰지 않음). 엔진 규칙·기존 테스트는 손대지 않았다.
- 테스트: `WebSessionTest`의 광고 정산 기대값을 +70%로, `CommerceTest`의 광고 창 기대값을 0으로 바꿈. `firstRunGuideSwipesLeaveEnergyAlone` 추가. 코어 134건 통과, 브라우저 ftuetest 통과.
- **주도 세션 확인 필요:** 광고 정산이 +100% → +70%로 줄었다. 경제 시뮬에서 광고 프로필 수치가 이 값을 가정하고 있었다면 다시 돌려 과금·광고 역전이 없는지 확인해 달라. api-changes.md에도 적어 달라.

## 상대에게 요청 (주도 세션) — v2 개편 12/2 (계획: [plan-v2.md](plan-v2.md))
- [x] (화면 세션이 처리, 사용자 지시 12/2) **에너지 30칸·1분 충전에서 새 플레이어가 첫 가이드 중 0/30이 된다**(ftuetest 새 게임 seed 5에서 재현, 상점 단계 전에 에너지 바닥). 가이드가 끝날 때까지(또는 첫 N번 밀기) 에너지를 쓰지 않게 해라. 엔진에 이미 있는 `freeSwipes`로 새 게임에 넉넉히 주는 방식이 가장 작다. 수치와 근거를 lead.md에 적어라.
- [x] (화면 세션이 처리, 사용자 지시 12/2) **실기기 버그 12/2 (급함): 오프라인 광고 +70%가 한 번이 아니라 다음 정산에도 붙는다.** `Engine.offlineBonus`가 `lastAdWatchDay`로 그날과 다음 날까지 `adLeftMs` 창을 열어 두기 때문이다. 사용자 결정: **광고 +70%는 지금 받는 그 정산 1회에만 붙는다.** 광고 창(`adLeftMs`, `adActive`)을 없애고, `watchAd OfflineDouble`이 지금 제안된 정산(`offlineAdOffer`)에만 70%를 더 주게 하라. 패스·울트라 보너스는 지금처럼 기간제로 둔다. 화면은 광고 '적용 중' 줄을 지운다.
- [ ] 오프라인 정산 최소 시간 5분(`minimumAwayMs` 300000)이 실기기 APK에서도 지켜지는지 확인하라. 5분 미만이면 카드도 광고 제안도 없어야 한다.
- [ ] **사용자 결정 12/2: 보조배터리 1개 = 에너지 +15칸 고정, 최대치를 넘어 쌓임.** 덱 파워(`deckPower`)와 교체 미리 보기(`deckPreview`)도 추가 요청. 모양은 plan-v2.md 약속 절에 있다.
- [ ] `setDeck`이 받은 순서를 그대로 지켜 줘라. 덱 화면에서 2번 슬롯을 바꾸면 새 앱이 2번 자리에 있어야 하는데, 지금은 맨 뒤로 가서 슬롯이 한 칸씩 밀려 보인다.
- [ ] 자동 정리 완전 제거, 과부하 → 직접 누르는 피버, 에너지 30칸·1분 충전, 앱 구매 즉시 장착 API. 화면↔코어 약속은 plan-v2.md에 있다. 세부 요청은 사용자가 따로 프롬프트로 전달한다.

## 상대에게 요청 (주도 세션) — review19test 12/2
- [x] 도전 결과 확인 뒤 대기 반영: `#chres-ok` 다음에 `#sheet.open #chal-go`가 다시 뜰 때까지 기다린 뒤 다음 시트를 연다.
- [ ] **기존 실패(네 브랜치 `7c63e4e`에서도 같음):** 로컬 Chromium에서 `verifyLateClick(browser, true)`(구형 WebView)가 매번 `a click at the prior release point must not close the new sheet`로 실패한다. 이 함수만 따로 돌리면 통과하고, 일반 `verifyLateClick` 다음에 돌릴 때만 실패한다. 입력 처리는 공동 영역이라 네가 원인을 봐 달라. 앞 페이지가 남긴 상태, 또는 `once` 리스너가 다른 이벤트에 먼저 걸리는 문제로 보인다.
- [ ] 앞의 late-click 두 개를 빼고 돌리면 `exercise` 99행(`09-notice-resumed`)이 30초 대기 끝에 실패한다. 직접 재 보니 시트를 닫으면 '목표 칩' 안내가 1초 먼저 나오고, 원래 문구는 1초쯤만 보인다. 2배 스크린샷을 찍는 사이에 그 1초를 놓치는 것 같다. 문구가 한 번이라도 다시 나왔는지를 기록해서 확인하는 방식이 안정적이다.

## 상대에게 요청 (주도 세션) — 급함: Actions 저장공간 초과 12/1
- [ ] GitHub Actions 저장공간이 무료 0.5GB를 넘었다(아티팩트 약 13GB). 사용자 승인을 받아 화면 세션이 지난 테스트 APK·스크린샷·터치 영상 674개를 지웠다. 남긴 것은 dae7709 APK(`notification-cleaner-debug` 15435272683), AAB 3개, 밸런스·실험 자료뿐이다.
- [ ] 다시 차지 않게 모든 `actions/upload-artifact`에 `retention-days`를 넣어라. 테스트 APK·스크린샷·터치 영상은 `retention-days: 2`, AAB·실험 근거는 지금처럼 30일 이내. 터치 영상(개당 40MB)은 실패했을 때만 올리고(`if: failure()`), 디버그 APK는 사용자에게 줄 빌드에서만 올려라.
- [ ] 같은 커밋을 여러 번 돌릴 때 이전 실행의 아티팩트를 지우거나 같은 이름을 덮어쓰게(`overwrite: true`) 하는 것도 검토.

## 상대에게 요청 (주도 세션) — 사용자 실기기 피드백 12/1 (테스트 APK e6e644b 계열)
- [ ] **(0) 시작 화면:** 앱을 켜면 빈 배경에 그림이 하나씩 뜬 뒤 게임이 나온다. Android 12+ SplashScreen API(앱 아이콘·배경색)를 쓰고, WebView 첫 화면 준비 신호(`window.Game.ready()` 같은 것)가 올 때까지 스플래시를 유지해라. 화면 세션은 웹 쪽 로딩 화면(로고·진행 바)을 맡는다.
- [ ] **(1) 상태바·내비게이션바 영역:** 페이지에 `window.setInsets(top, bottom, left, right, statusBar)`(CSS px)가 생겼다. 앱 시작·바 변경·회전 때 불러 줘라. top/bottom은 **보이는 채로 남는 바**(전체 화면이면 0, 그래야 판이 안 튐), statusBar는 숨겨져 있어도 **상태바 높이**(`getInsetsIgnoringVisibility(statusBars)`) — 위에서 당길 때 상태바가 잠깐 나타나도 알림창이 그 아래에서 시작한다.
- [ ] **(2) 오프라인 보상 최소 시간:** 2분만 나갔다 와도 복귀 정산 카드가 뜬다. 최소 5분(원격 조정 키로) 미만이면 정산·카드를 띄우지 마라(시간은 다음 정산으로 이월하거나 버리는 것 중 경제 영향이 작은 쪽을 골라 근거를 적어라).
- [ ] **(5) 패스 환불 후에도 혜택 유지:** 게스트 계정에서 테스트 결제 → 환불했는데 패스가 계속 이용 중이다. 앱 시작·복귀 때 Play Billing `queryPurchasesAsync`로 구독·패스 상태를 다시 확인하고, 사라진(환불·취소·만료) 구매는 혜택을 끊어라. 가능하면 Play Voided Purchases API를 서버에서 확인. 남은 기간은 코어가 `panel().bm`에 만료 시각으로 내주면 화면이 표시한다.
- [ ] **(6) 밀기 에너지 설계:** 충전 1초에 1칸이라 사실상 무한이다. 사용자는 에너지가 의미 있는 자원이길 원한다. 충전 간격·최대치를 다시 설계하고(예: 기본 충전 간격 늘림), 충전 속도·최대치를 강화(백업 상점·클라우드 상점 등) 항목으로 열어라. 보조배터리 가치도 같이. 시뮬 16/16·과금 역전 0 유지 근거를 lead.md에 적어라. 값이 정해지면 화면 세션이 에너지 표시와 연출을 맞춘다.

## 상대에게 요청 (주도 세션) — 12/2 계층·동기화 잠금
- [ ] **동기화 잠금 규칙(사용자 결정):** 클라우드 동기화는 마지막 동기화(또는 첫 판) 이후 공장 초기화를 N회 해야 열린다. 매 동기화 뒤 공장 초기화 0~N-1회 구간에서는 동기화 불가. 코어 `canSync`에 넣고 `panel().syncMinResets`(N)를 내 달라. 화면은 `P.resets`(동기화 이후 초기화 횟수)와 `syncMinResets`(없으면 3)로 동기화 영역을 덮고 버튼을 막는다. N 값은 시뮬로 정하고(반복 동기화 목표 30~60분과 같이), 16/16·역전 0 유지 근거를 lead.md에 적어라.

## 상대에게 요청 (주도 세션) — 이전 (12/2부터 Android CI·실기기·화면 검사 항목은 화면 세션과 사용자가 맡는다)
- [ ] 한국어 문장 규칙(README '한국어 문장' 절) 적용: 네가 쓰는 화면 문구·스토어 문구·보고서에 im-not-ai 스킬을 써라.
- [ ] f05b439 기준 Android 라이트·다크 새 설치 검사: 첫 강화·5연타에서 `fresh-act upgradeN done`과 `visual-error` 0건 확인.
- [ ] `scripts/android-smoke.py`·`android-fresh-touch.cjs`: 앱 실행 직후 "창 포커스 못 받음"이면 실행 단계를 1회 재시도. 인프라 실패가 앱 실패로 집계되지 않게.
- [ ] 다음 Android CI 때 강화 ×1 같은 자리 5연타 → 같은 앱 +5 확인 단계 추가(7276f02 커밋의 동작).

## 참고(주도 세션)
- 개발 서버 하나에 브라우저 두 개를 동시에 붙이면 같은 게임 상태를 공유해서 '이미 사라진 알림이에요'가 나고 판이 멈춘 것처럼 보인다. 검사는 한 번에 하나씩 돌린다.

## 기록
| 커밋 | 무엇 | 검사 | 비고 |
|---|---|---|---|
| (이번) | 초기화 시트에 1단계·2단계 환생 표시와 설명 한 줄, 동기화 영역을 공장 초기화 N회 전까지 어둡게 덮고 자물쇠·k/N 표시(버튼도 막음). 남아요/사라져요 한 줄 라벨. 이모지(🔒⚡☾✕✓⚠🎁★) → 머티리얼 선 아이콘. 칩 달아오름 다시(칩 안 불·테두리·전기·튀는 불꽃), 폭발 색 유지(진한 몸통·얇은 고리), 카드 파편 유리, 레벨업·피버 발동 정리 | 패널·상점·돌발·메타 통과, 사진 확인 | 코어 `syncMinResets` 요청 |
| (이번) | **VFX 통일 2차(방향 정정):** 효과는 빛 렌더링으로(스티커는 글자만). 연쇄: 판 조명 내림 + 앱 색 몸통 위 가산 폭발(흰 번쩍·빛 덩어리·광선·고리), 직전 터진 자리→이번 자리 번개(재분기·깜빡임), 4+ UI 가로 찢어짐 글리치(어두운 네모 → 줄 밀림·색 갈라짐), 6+ 좌우 2차 폭발·상단 UI 흔들려 떨어짐, 9+ 화면 유리 금·금빛 대폭발·UI 전체 무너짐→복귀. 행운 알림 슬롯머신 릴 3개(드르르륵 → 철커덕 ×3 → 빠밤, 결과는 코어 값). 레벨업·피버 발동도 같은 키트 | 시계 고정 캡처(연쇄 3·6·10, 슬롯 5프레임), ftue·meta·panel·bm·event 통과 | vfx-tone.md 개정, 발주 보드를 렌더링 텍스처 4장(빛·폭발·번개·유리)으로 교체 |
| (이번) | **VFX 통일 1차:** 게임 전체 톤 기준 `docs/design/vfx-tone.md`(밝은 유리 알림창 + 캔디 스티커). 픽셀 효과(pixelfx 번들, `px`·`pblob`·`pstar`·`pring`·`plaser`·`pbeam`, 화면 픽셀화) 제거 → 잉크 외곽선 스티커 키트(`stk`, `popDraw` 캔디 팝, `stkRing`, `bit`, `celebrate`). 연쇄 터짐 레시피(앱 색 팝 + 분야별 조각 + 4연쇄 고리 + 6연쇄 좌우 팝 + 9연쇄 금빛 팝), 레벨업·피버 발동·과부하 파동·초기화 같은 키트로. 빛 번짐은 받침으로만, 색 번짐 ×0.3 | 사건별 시계 고정 캡처(연쇄 3·6·10, 레벨업, 피버, 파동, 초기화), ftue·meta·panel·bm 통과 | `pfx.bundle.js` 삭제(build.py에서 복사 안 함). 발주 VFX 1~5가 오면 같은 이름 조각을 그림으로 교체 |
| c1ff230 | 스토어 스크린샷 재촬영: 새 화면 기준 한·영 6장씩(`docs/design/brand/screens/<lang>/`), 다시 찾은 사람의 화면(첫 방문 안내·가이드 줄·초반 목표 칩 없음) | 12장 캡처 오류 0, 합성본 확인 | 비공개 테스트 등록에 사용 |
| 6d1f0c4 | **주도 세션 요청 처리:** 에너지 칩 '12/12 +N'(보조배터리 여분은 초록 +N, `powerBankReserve`), 상세 카드 충전 간격 소수점(`chargeEveryMs`, 1.7초 등)·한 줄에 한 정보·여분 사용 순서 안내. 패스 '이용 중 · 약 N일 남음'(`passExpiryEstimated`) | 보조배터리 사용 후 칩·카드 2배 사진, play·settings·panel·bm 통과 | |
| 22a79f6 | (0) 시작 로딩 화면: 그림이 다 들어올 때까지 로고·진행 바·팁만 보이고, 타이틀은 완성된 상태로 한 번에 나타남 | 그림 로딩을 1.5초 늦춘 브라우저 시험, 회귀 통과 | 네이티브 스플래시는 요청 (0) |
| 586589a | (3) 과부하: 절반 찼을 때 설명, 100% 될 때마다 '지금 연쇄를 만들면 파동' 안내, 상세 카드에 막대. (4) 목표 칩 카드: '다음 앱 · 이름' + 진행률 막대 + 보유/가격 + 사러 가기. (5) 패스 카드 '이용 중 · N일 남음' | 카드 2배 사진 확인 | 패스 환불 반영은 요청 (5) |
| d9ce19b | (1) 상하단 시스템 바: 모든 안전 영역 값을 `--st/--sb`로, 앱이 `window.setInsets(top,bottom,left,right,statusBar)`로 알려 주면 판을 그 사이에 배치(전체 화면이면 그대로), 알림창은 상태바 아래에서 시작, 시트 끝은 내비게이션 바 위. 앱이 알려 주기 전 Android는 알림창에만 28px 여유 | 36/28px 모의 시험 사진, 회귀 통과 | 요청 (1)을 `setInsets` 호출로 구체화 |
| c145599 | (7) 일일 도전: 마지막 10초 효과가 가이드용 '화면 전체 어둡게' 그림자를 빌려 써서 화면이 깜빡이고 끝난 뒤에도 어둡게 남던 것 수정(숫자만 톡톡). 시계를 왼쪽 위로, 결과 뒤 도전 화면으로 돌아가 새 최고 기록 표시, 인정 안 된 판은 이유 안내 | 60초 실제 플레이 2회, 결과 카드·도전 화면 확인 | |
| 74fe360 | 화면 문구 정리 1차: ko.json 770개 전수 읽기, 45개 수정(개발 용어 '물리 폭발·적립·환산·수령·UTC 자정' 제거, 번역투, 합니다체 1곳), im-not-ai 점검으로 연결어미 뒤 쉼표 5곳 제거, 알약·값 칩 줄바꿈 금지 | 14개 시트 자동 줄바꿈 검사(360·390px): 고아 줄 0(검출 2건은 배지 위치로 인한 오탐, 사진 확인). play·theme·settings·panel·bm·cos 통과 | 문구 키는 그대로, 값만 바뀜. en.json 무변경 |
| 874ebf8 | 가이드 손가락 정리: 제목 21px→16px(다른 글자와 균형), 판 자체 밀기 힌트가 가이드 밑에서 다른 높이·반대 방향으로 같이 돌던 것 끔, 가이드 부품 클래스 충돌(`.sw` 토글 손잡이, `.rip` 눌림 효과)로 생긴 회색 점 제거, `> > >`를 밀기 선 끝으로. 화면 전체 한국어 줄바꿈 규칙(keep-all, text-wrap) | 라이트·다크 2배 사진 3프레임 확인, play·theme·settings·event·panel·bm 통과, 패널 5종 줄바꿈 확인 | 눌림 효과 애니메이션이 가이드 것과 이름이 같아 덮어쓰이던 것도 같이 바로잡힘 |
| f05b439 | **주도 세션 요청 처리:** `pulseUpgrade()` 마지막 키프레임에 `opacity` 추가(모든 키프레임 같은 속성). 구매·동작 뒤 연출(`afterVisual`)을 try/catch로 감싸 연출 오류가 동작 실패로 번지지 않게 함(`fresh-act <act> visual-error` 기록) | 브라우저에 구형 WebView처럼 부분 키프레임을 거부하는 검사를 끼워 실행: 강화 1회 +1, 같은 자리 5연타 같은 앱 +5, 상점 구매 1회, 부분 키프레임 0건 | Android 라이트·다크에서 첫 강화 `fresh-act upgradeN done` 확인 부탁 |
| beea4c8 | 첫 가이드: Lv1(첫 앱이 아직 안 열림)에서 '알림창을 내려 다음 앱 확인' → '손전등 · Lv 2에 열려요 · 계속 밀어요'(누르면 밀기 시연). 가이드 말풍선 문장 잘림 → 줄바꿈 | 브라우저 실제 터치 2분: Lv1 안내 확인, 말풍선 2줄 표시. ftue·play·theme·panel 통과 | 새 문구 키 `look_reach_level`(ko·en) |
| 7276f02 | 강화 시트가 열려 있는 동안 줄 순서 고정. 연타하면 손가락 아래 앱이 바뀌던 문제 | 브라우저 실제 터치: 1탭 +1, 5연타 같은 앱 +5, 버튼에서 끌기 0회 실행, 상점 구매 1회 | 화면 영역만 수정 |
| 6320d08 | 2차 독립 재검수 문서 `docs/qa/v1.9-recheck-f011a8a.md` | — | f011a8a 통과, 실기기 확인 대기 |
| 5b33146 | 1차 재검수 문서 | — | |
| 328014f | 대체 클릭 되돌림, 클릭 시각 추적 | Android CI 전부 통과 | |
| a1fabc8 | 시트 전환 중 탭 보호, `fresh-act` 추적, `BridgeSlow` 로그 | 브라우저 회귀 통과 | |

### 12/4 파티클 v2 · 책상 배경 교체
- `docs/design/cosmetics/title-bg/fx.js` 공용 렌더러 + `fx.json` v2(바닥 다각형·물웅덩이 타원·지평선 좌표). 파문은 물웅덩이 안에서만, 처마 물방울은 화분 윗선에서 멈춤, 우산 끝은 젖은 바닥에 작은 튐.
- preview.html·title-v3plus.html 모두 fx.js 사용. 서리 낀 책상 배경 삭제 → 불빛 광장(title_bg_winter_lights_plaza) 재발주.
- 12/4 후속: 파티클 가시성 상향(눈 크기·밝기·테두리, 벚꽃 크기·그림자, 반짝임·파문·물방울 확대), 옥상에 가랑비(rain: 웅덩이·바닥만 겨냥) 추가. 불빛 광장 수령 → webp/썸네일·fx(전구 줄 twinkle·트리 전구·가로등·눈) 적용.
- 리드 da9f2ab 확인: SD 대화창 밖 배치 OK. 타이틀은 v3+ 꾸미기 미적용(텍스트 로고·부채꼴 스택/99+/후광/색 타일 없음), 꾸미기 FX는 자체 title-fx.js + fx.json v1 → fx.js v2로 교체 필요.
- 12/4 리드 59546ec 검수: 7개 테스트(onb·vn·pace·lv·ct·panel·ftue) 통과(paneltest 회귀 해소). 타이틀 v3+ 한·영·412·움직임 줄이기 OK, fx 해시 일치·?fxgeo 좌표 일치, 로딩 SD 짝 OK, P 강조 OK.
  남은 것: (1) 하단 홈 바가 개인정보·약관 링크와 겹침 (2) 교환소 미리보기 '닫기'가 상태표시줄 시계를 가림 (3) 로딩 로고가 글자 — 이미지 로고로 통일 권장. Android 스모크는 에뮬레이터 없어 미실행.
- 12/4 타이틀 미르 발밑: 흐림·발밑 그림자 제거, 발끝을 밀어서 시작 버튼 뒤로(버튼 불투명도 ↑). 게임 f11은 대화용 종아리 컷(아래 페이드)이라 타이틀 전용 전신 `tools/game-page/ui/mascot-f/f11_title.webp` 추가. 복장 타이틀 자세 4종 재발주(f22·f51·f46·f21 참고, refs/pose2_*.png).

## 12/4 화면 세션 직접 수정 (타이틀·온보딩 SD)

- 타이틀: 기본 미르를 전신 `f11_title.webp`로 바꾸고 다리 아래 흐림을 없앴다. 발은 밀어서 시작 막대 뒤로 숨는다(360×780·412×915·360×800 확인).
- 계정 선택·법적 링크가 있을 때 홈 막대를 숨겨 겹치지 않게 했다. 교환소 미리보기에서는 가짜 시계 줄을 숨겨 닫기·탭 버튼과 겹치지 않는다.
- 로딩 로고를 글자 대신 언어별 로고 그림으로 바꿨다.
- 복장 타이틀 새 포즈 3종(겨울 니트, 겨울 우편, 해빙 출근)을 반영했다. 우비는 지금 그림을 유지하고 재발주는 취소했다.
- 온보딩 SD: 360px 기준 76px → 112px(위쪽 상자 단계는 94px). 이름표는 SD 바로 아래 상자 윗선에 붙는다. 칭찬처럼 상자가 위에 있으면 상자를 SD 높이만큼 내려 판 강조와 겹치지 않는다.
- 테스트 onb·vn·pace·lv·ct·panel·ftue 7종 통과.

## 12/4 SD 전부 v5 시안 기준으로 맞춤 (화면 세션 직접)

- 원칙: 화면(SD·배치·크기)은 화면 세션이 v5 시안(「방해 금지 시안 5차 · 실제 게임 화면」)을 기준으로 직접 고친다. 병행 세션에 화면 작업을 넘기지 않는다.
- 로딩: 위쪽 "방해 금지 켜는 중…" 알약, 로고는 위에서 92px, SD는 화면 44% 지점 가운데 170px(390 기준), 카드는 아래 64px에 진행 막대 → "알림 정리하는 중… %" → "팁 · 문구" 순서.
- 레벨업: SD 최대 200px, 가운데, 확인 버튼 윗부분 뒤에 40px 걸침. 목록이 길면 줄이거나 숨김.
- 온보딩 SD: 구매 감사 A(#alli)와 같은 규칙. 140px, 아래 28px은 대화 상자 뒤로 가려지고 작은 이름표(12px)가 상자 모서리에서 SD 발치를 덮음.
- 쉼터(S5): 58px 동그라미, 얼굴 위주 자르기(50% 18%), 도크 윗선에 12px 걸침.
- 빈 화면(S7): SD 120px 그대로, 버튼은 금색.
- 테스트 7종 통과, 360(ko/en)·390 확인.

## 12/4 SD 다시 자르기 · 대화창 레이어

- 대화창 쌓는 순서: 이름 캡슐 > 검은 테두리 대화창(얕은 그림자) > SD. SD는 상자 뒤로 들어가 테두리를 자르지 않는다.
- SD 21장(b04 b08 b09 b10 b11 b12 c01 c02 c04~c12 d09 e05 e12 g12)은 원본 시트에서 칸 경계를 넘어 그려져 있어 잘리거나 옆 칸 조각이 붙어 있었다. `tools/commissions/recut_components.py`로 스티커 덩어리 단위로 다시 잘라 ESRGAN 2배 후 교체했다.

## 12/5 주도 세션 bd86acb 병합 · 첫 흐름 점검

- `bd86acb`(결제 검증·순위 재생·세이브 이관·원격 설정·페이싱) 병합. 남긴 "화면 세션 요청" 4건(결제 계정 키·지급 전 검증·저장 후 소비, `beginWeeklyL1`·`rankMoves`, `readCloudSave`/`writeCloudSave`, 튜닝 캐시)은 모두 Android 호스트(Kotlin) 안의 일이라 역할표대로 주도 세션 몫이다. 화면은 지금처럼 `rankSubmitL1`만 부르고, 호스트가 `challengeStartV2` 중계 때 `beginWeeklyL1`을 붙이면 된다.
- 첫 실행 21장면(360×800 ko) 점검. 레벨업 축하 파편이 "새로 열림" 목록과 버튼 글자를 덮던 것을 카드 안쪽 뒤로 보냈다(`fanfare(power, under)`).
- 테스트 7종 통과.

## 12/5 레벨업 SD·온보딩 SD 다양화
- 레벨업: 해금 목록이 길면 SD가 숨던 규칙을 없앴다. SD는 늘 150~200px로 서고, 목록은 스크롤되며 아래쪽이 더 있으면 흐려진다(`.l3-mid.more`).
- 온보딩: 12단계마다 그 단계 내용을 연기하는 기존 SD를 따로 쓴다(d02 b09 c04 a09 a02 g10 g09 g04 g07 d01 a05 a10). 추가 발주 없음.
- 주도 세션 444cd82 병합. 회귀 7종 통과.
- 레벨업 상단: 숫자·LEVEL UP 줄이 글자 간격 끝 여백 때문에 2~5px 오른쪽으로 쏠려 있던 것을 화면 중심 ±1px로 맞췄다(4·10·17·128 측정).
- 레벨업 배경: 회전 광선·떠오르는 캡슐은 사용자 반려로 뺐다. 아래 부채꼴 빛은 SD 중심(아래에서 SD 높이 55%)에 맞췄다. 구성은 현행 유지(사용자 결정): 배경 다크, 새로 열림 카드만 화이트 테마(흰 바탕·진한 글자·분홍 NEW 캡슐).
- PRO 해금: 실제 엔진은 PRO를 26레벨부터 따로 알린다(Content.kt launchPro). LV4에 시계 PRO가 같이 보인 것은 캡처 스크립트가 해금 표의 앞 5개를 임의로 넣었기 때문이다.

## 12/5 주도 세션 감사 36456ea 반영
- §3 온보딩 대사 18줄을 ko/en에 그대로 넣었다. 칭찬 단계는 "히익, 제가 더 놀랐어요!"에 맞춰 SD를 만세(a10)에서 깜짝(b03)으로 바꿨다.
- §2 대화 상자: 본문을 상자 안에서 세로 가운데로 맞추고(flex 중앙, 본문 min-height 제거), 온보딩 상자 높이를 단계와 관계없이 86px로 통일했다. 상자 위치는 강조 영역을 가리지 않는 것이 우선이라 단계별 위·아래 배치(onb-high·onb-dock)는 유지한다. 직접 밀기 단계의 반짝이는 줄은 12단계 캡처에서 가려지지 않음을 확인.
- §1 '알리' 명찰: 현재 소스·번들 모두 미르. '알리'는 21d3373(12/3 14:40)~50801fa(12/4 11:18) 사이에만 있었고, 이 기간 CI로 성공한 APK는 없다(마지막 성공 abed120, 12/3 04:29, 대화 장면 이전). v5 시안 이미지는 이름 변경 전에 찍어 '알리'로 남아 있다.

## 12/5 미루 v5(9fbb698) 병합 뒤 화면 세션 할 일
1. 첫 방전 카드: 다음 한 칸·완충 시각, 알림 예약 상태, 지금 할 수 있는 일 2~3개(받기함·도전·강화)를 한 장으로. h01 납품 전에는 a08.
2. 도크 기능 첫 사용 안내: 첫 밀기 앞 도크 순회가 빠졌으므로 상점·강화·덱·받기함·메뉴를 처음 열 때 SD 한 줄(g09·g04·g07·d01·g10).
3. 알림 받기 선택 화면(notice_offer) 버튼을 게임 버튼 체계로(주 버튼 금색, 보조는 흰 외곽), 360 en 줄바꿈.
4. 미루 터치·시간대·기억 반응 14종의 SD 등장 연출(튀어오름·말풍선 위치), h02·h03 납품 시 교체.
5. 안드로이드 푸시 아이콘: 지금 시스템 기본 아이콘. 흰 단색 종 아이콘(벡터)과 큰 아이콘(미루 얼굴 e01)을 직접 만든다. 발주 불필요.
6. feelParams 연결(밀기 판정·히트스톱·진동·연출 길이).
7. 발주: mascot-h 3종 pending 등록. 스토어 아이콘·피처·스크린샷은 사용자 신호 뒤.

## 12/5 온보딩 SD 복귀 (사용자 지시)
- 전신 컷은 인사·폰 속 세상, 알림 질문과 그 대답(예·아니오·안 됨), 넘겨주기(끝)에만. 그 사이(알림 쏟아짐·펑·포인트·밀기·놀람·신남·배터리·첫 레벨·첫 해금)는 SD + 해당 화면 강조.
- 배터리 단계는 위 배터리 칸, 첫 레벨은 Lv 칸, 쏟아짐·펑은 판을 밝힌다(상자는 위로). 강조 위치는 HUD가 자리 잡은 뒤 한 번 더 계산.
- 강조 칸 위에 흰 장갑 손가락이 톡톡 누르는 반복 연출(포인트·배터리·레벨). 지금은 코드로 그린 임시 손, ui-hand 납품 뒤 3프레임으로 교체.
- 알림 질문: 실제 푸시와 같은 미리보기 카드 + 굵은 외곽 금색 "완충 알림 받기" + 밑줄 글씨 "괜찮아요, 그냥 할게요".
- 발주 pending: mascot-h(상황 반응 3), ui-hand(장갑 6프레임), mascot-i(하이파이브·쓰다듬기·찌르기·따라보기·선물·빼꼼 8).

## 12/5 온보딩 대사 개편·하이파이브·방전 카드
- 대사 정본 CSV(miru-dialogue-revised-v5.csv)의 onb_* 18줄을 고치고 miru_copy.py로 i18n 생성. 말맛(띵동·히익·짤랑·와르르), "알람"→"알림" 통일, 말줄임 연속 제거, "~대요" 전언체 제거.
- 새 단계 high_five(첫 폭발 뒤): 미루가 손바닥을 내밀고(b02, i01 납품 뒤 교체) 탭하면 "짝!" 팝·진동·SD 교체(b06→i02) 후 다음 장. onbtest에 반영.
- 방전 카드(에너지 0, 도전 밖): 미루 SD(c03, h01 납품 뒤 교체)+말풍선, 10칸 배터리(첫 칸 충전 진행), 다음 한 칸·완충 시각과 남은 시간, 완충 알림 예약 표시, "그동안 이건 어때요?" 받기·일일 도전·강화 줄 버튼. QA: window.__emptyCard().

## 12/5 미루 감탄사·말투 정리
- 어이쿠 → 힝 (onb_battery_empty, en Aww). 흠·후우·휴·어라·음·야무지게·제법 같은 어른스러운 말을 히익·헤헤·짜잔·우와·헥헥으로 바꿈.
- 남한테 들은 투의 "~대요"(키울 수 있대요 등 5줄)를 미루가 직접 말하는 "~해요"로 바꿈.
- 바뀐 키 30개, 원본은 miru-dialogue-revised-v5.csv. 테스트 7종 통과.

## 12/5 납품 에셋 적용 (ui-hand, mascot-h, mascot-i)
- 흰 장갑 tap1~3 프레임을 온보딩 강조 영역의 톡톡 애니메이션에 연결(임시 SVG 삭제). swipe1~3은 보관만 함.
- 하이파이브 i01→i02, 방전 카드 h01, 미루 톡톡 2·3·4단계 i04·h02·i08, 스팸 전화 h03, 받을 보상 권유 i07, 돌아왔을 때 i08, 오래 쉴 때 i05/i06.
- 새 상호작용: 미루를 길게 누르면 쓰다듬기(i03, miru_pat 대사 3종 + 꾹 눌리는 움직임). 짧게 누르면 지금처럼 톡톡.
- 이미지 원본은 tools/game-page/ui/(hand, mascot)에 둠. 빌드가 img/ui를 거기서 통째로 복사함.
- 방전 카드: 미루 그림 높이를 말풍선 높이(100px)에 맞춤, 말풍선 꼬리 삭제.

## 12/5 알림 아이콘·도크 첫 안내·스와이프 장갑·손맛 수치
- 알림: 상단바 흰 종(ic_stat_miru), 큰 아이콘 미루 얼굴(miru_notify_large, b01에서 자름), 강조색 앰버.
- 도크 첫 사용: 상점 g09, 강화 g04, 덱 g07, 보상 d01, 메뉴 g10. 처음 열 때 한 번, 화면 아래 작은 카드(3.8초 또는 탭으로 닫힘). 대사 dock_* 5줄.
- 온보딩 "쓱 밀어 봐요": 흰 장갑 swipe1~3이 반짝이는 줄 위를 오른쪽으로 밀어 줌.
- 손맛(feel-params v1): snapshot().feelParams를 읽어 밀기 인식(62/26·0.55/가로 1.2배), 연쇄 간격(75/115, 150−8k 최소 95, 낙하 40, 예산 2.8초), 히트스톱(45~100 + 진입 0~20, 움직임 줄이기면 0), 지갑 숫자(460/큰 기록 650) 적용. 피버·레벨업 시간·두 번 진동은 아직.
- 도크 첫 안내 카드: SD 위치 규칙(대화창 위에 서고 이름표는 SD 아래 박스 위쪽)에 맞춤. 구형 WebView용으로 Object.hasOwn·||=·replaceAll 제거.
- 도크 첫 안내 레이어 순서: 이름칩 > 대화창 > 일러스트(일러스트가 대화창 뒤). 코너 대화창·VN 대화창은 이미 같은 순서.
- SD 대화창 공통 규칙(.mt): 세 대화창(온보딩 VN, 구석 미루, 도크 안내)이 같은 클래스를 씀. 호스트 .mt가 레이어를 가두고 일러스트 .mt-sd(-2) < 대화창 면 .mt-surf 또는 .mt-pseudo::before(-1) < 이름칩 .mt-nm(1). 면·칩의 모양(색·테두리·모서리·그림자)도 이 한 곳에서 정함. 위치만 각 화면 CSS에 남김. 새 SD 대화창은 이 클래스만 붙이면 됨.

## 12/5 미루 한 창구·라이트 고정·버벅임
- 알려 줄 것은 전부 미루로: 도크 첫 안내 카드(#dkh) 삭제, miruSay로 말함. 미루 대화 중 다른 곳을 누르면 바로 칩(#mrest)으로 돌아감.
- 칩 빨간 점: 칩이 얼굴을 자르던 overflow를 빼고 얼굴 이미지만 둥글게 자름. 점은 칩 밖 위쪽에 최상단(z 2).
- 테마: 시스템 설정과 상관없이 항상 라이트. prefers-color-scheme 미디어 쿼리를 라이트 고정으로 바꾸고 day=true.
- 버벅임: (1) 화면 효과가 없을 때는 2D 장면 캔버스를 그대로 보여 주고 WebGL 텍스처 업로드(매 프레임 CPU 27%)를 건너뜀. (2) 처음 안내 스포트라이트가 매 프레임 레이아웃을 읽고 쓰던 것을 0.12~0.25초 간격, 바뀔 때만으로. (3) 하단 도크의 실시간 블러(backdrop-filter) 제거.

### 12-05 · 빈 대화창 · 위 버튼 · 해상도 고정 · 숨은 애니메이션
- 빈 대화창: 미루가 나오는 0.5초 사이에 다른 곳을 누르면 칩으로 돌아갔다가, 남은 등장 타이머가 내용 없는 상자를 다시 띄우던 버그. 쉬러 갈 때 등장 타이머도 지우고, 타이머는 대사가 없으면 아무것도 안 함.
- 다음 행동 버튼(#next-cta)은 온보딩 미리보기 단계에서만 보임. 그 밖에는 미루 대화의 버튼만 (그 버튼이 숨은 #next-cta를 눌러 같은 동작).
- 해상도: 느린 폰에서 캔버스 배율을 1 → .75 → .6으로 내리던 자동 품질을 없앰. 해상도는 시작할 때 한 번 정하고 안 바꿈 (보드/효과층 최대 1.5배, 글자층 최대 2배). 느린 폰은 무거운 빛 효과만 끔(fxLow, 한 번 켜지면 유지). 크기가 실제로 바뀔 때만 캔버스를 다시 잡음.
- 안 보이는 오버레이(#spot, #bestpop, #evbar, #fever-fx)의 반복 애니메이션은 꺼져 있을 때 멈춤 (공통 규칙 한 줄).

### 12-05 · 모두 강화 · 강화 아이콘 · 레이아웃 정의
- 모두 강화: 덱에 안 낀 보유 앱도 포함 (Engine.upgradeOrder = 덱 먼저, 나머지 뒤). 버튼 활성 여부도 같은 목록으로 계산. 테스트 추가.
- 보드 강화 4줄(과부하·샌드위치·넓은 알림창·와일드)과 강화 완료 팝업에 공통 스티커 아이콘(boostIcon, img/ui/boost). ui-boost 6종 반입 완료 (모두 강화 팝업은 up_all, 그 밖은 up_one).
- 레이아웃 정의 docs/design/layout-v1.md: 영역 5개(상태줄·HUD·보드·미루 자리·도크) + 레이어 표(--z-*). 13개 요소를 표로 옮김(값 동일).
- 스모크: 초기화 확인 버튼 문구를 지금 문구로 맞춤.

### 12-05 · 보드 상자 하나 · HUD 세 줄 · 미루 버튼 결과
- 평소 화면(2D 캔버스 #stage-2d)은 전체 화면, 플레이 중(GL 캔버스)은 상태바를 뺀 상자에 그려져 보드 크기가 바뀌던 것: 두 층 모두 place()의 같은 상자(화면 전체)를 씀. 쓰지 않게 된 insetPx 삭제.
- HUD 겹침: Lv 칩을 1줄(포인트·에너지와 같은 줄)로, 목표 칩은 타일 글자 아래와 첫 줄 사이 가운데(--goal-top/--goal-h, placeNextButton에서 계산)로.
- 미루 버튼으로 강화·구매하면 미루가 결과를 말함 (miru_done_up / miru_done_buy, 대사집 신규 2행).

### 12-15 · 획득 팝업 흐름 연결 · 제목 대비 · 회전 효과 제거
- 연결: 배터리 충전(buyItem으로 배터리만 오를 때, k05), 변이 연구·체험(k04), 교환권 배정 ★/변이(k06) → 획득 팝업. 레벨업 화면은 새로 열린 게 있으면 unlock 빛(원뿔 부채 대신), 신기록 팝업은 record 빛(회전 광선 대신).
- 제목 대비: 빛 레이어가 제목 위에서 사라지게 마스크, 제목·설명에 카드색 테두리 빛.
- 회전(spin·orbit) 전부 제거. PRO는 번개 번쩍임(strike), 충전은 위 화살표(arrows), 변이는 DNA 나선 좌우(helix).
- 새 i18n: aq_head_charge, aq_charge_sub, aq_head_mut, aq_mut_sub, aq_head_mut_trial, aq_head_voucher, aq_voucher_star, aq_voucher_mut. QA 훅 __best(신기록 팝업).
- 발주: VFX 22(fx-popup2) 8종, 세로 번개·화살표·이중나선.
- VFX 22 도착·적용: tools/game-page/ui/fx/{strike-v, strike-fork, bolt-cluster, strike-flash, arrow-big, arrow-stream, dna-helix-v, mut-sparkle}.webp (흰색+밝기 알파, 320). 충전 큰 화살표는 사라지지 않고 계속 밀어올리는 push 동작.
- 피드백 반영: 번개·충전·변이·유료 패스는 아이콘 뒤에 어두운 무대(AQSTAGE)를 깔아 빛 텍스처가 시트처럼 보이게. 변이는 dna-swirl 가운데, 유료 패스는 분홍·보라·금 그라데이션 빛. 충전에서 charge-frame 뺌. 상단 작은 제목(.aq-h)은 이벤트 색 알약 배경 + 흰 글자.
- 나머지 9종(새 앱·새 등급·★ 강화·이벤트 카드·교환권·속도 패스·해금·신기록·보상)도 같은 수준으로: 사건별 어두운 무대 색 + 밝은 빛 색으로 다시 맞춤.

## 팝업 마감 (1·2·5·3·4)
- 윗부분(빛 무대) 30% 높임, 신기록 반짝이 좌우 대칭, 도는 빛줄기(conic) 전부 부드러운 빛 텍스처로 교체.
- 성능: 레벨업 화면 backdrop blur·drop-shadow 제거(번호 빛은 text-shadow 정적 글로), 신기록 팝업 blur 제거. 1배 레벨업 46→60fps, 4배 감속에서 팝업 45~53fps. 판 캔버스 3장(GL·2D·글자)은 한 rAF 루프로 함께 그려지고 해상도 상한 2배라 따로 노는 문제 없음.
- 미루 한 번 누르기 카드가 떠 있을 때 팝업·레벨업이 열리면 미루가 물러남.
- 영어 13종 팝업 제목·머리띠·도장 넘침 없음.
- 효과음: 획득 팝업 13종마다 신스 효과음(AQSFX.A, 대안 B). 신기록 팝업도 record 소리. 후보 아티팩트 "획득 팝업 효과음 후보".
- 판 플레이 성능: 연쇄 순간 화면 효과(충격파·열기·색 번짐·글리치·노이즈)를 장면 복사 없는 빛 전용 GL 덧칠로 바꿈. 15초 스와이프 1배: 31→47fps, 50ms 넘는 프레임 94→13. 유리 깨짐·TV 꺼짐·색 보정만 기존 전체 패스.
- 획득! 도장은 아이콘 칸 우상단 모서리 기준, 미루는 카드 상자 기준(왼쪽 위, 약 78% 보임)으로 좌표 고정.
- 신기록·레벨업 새 설계 시안 + 발주 ui-celebrate 4종(메달·전광판·트로피·리본). 에셋 도착 후 구현.

### 12-15 · 신기록·레벨업 재설계 · 효과음 레퍼런스
- 신기록: 전용 #bestpop 삭제, 공통 획득 카드(showAcquisition, opts.btns)로. 트로피 아이콘, 미루 k03 카드 가운데 위. 점수는 발라트로식 롤업(12단계 펀치+코인 틱) → 카드 흔들림 + 코인 12개 + ×2 찬스 도장 다시 쾅. 새 i18n best_x2_tag, best_total.
- 획득 팝업 미루 위치: 모든 획득 카드에서 가운데(.aq-miru left:50%).
- 레벨업: 초기화·동기화와 같은 의식 화면(ceOpen, CE.SK.gold). 메달 + 번호 스티커, 별 조각 3번 빨려듦 → 번호 교체 쾅(번쩍·흔들림·링·색종이). 새로 열린 항목은 자물쇠가 흔들리다 날아가며 아이콘 팝 + NEW 도장. 열린 게 있으면 카드 아래 축하 미루(b02). 결과 버튼은 dataset.ready 뒤에만.
- 작은 레벨업 띠(lvMini): 밝은 카드 + 금 테두리, 메달 62px 번호 롤링.
- 에셋: ui/cel/medal.webp, trophy.webp 사용. board·ribbon은 폭이 고정이라 쓰지 않음.
- 성능: 1배 레벨업 59fps·신기록 58~60fps, 4배 감속에서 평소 화면과 같은 수준.
- 팝업 점검: 확인·선택·보상·복귀·목표 도움말은 괜찮음. 에너지 도움말(회색 비활성 버튼만 있는 카드)과 피버 도움말(빈 게이지+글자)이 밋밋함 → 다음 손볼 후보.
- 효과음 CC0 레퍼런스 70개(장면 12곳)와 미디 메모: docs/design/sfx-midi-refs.md, 아티팩트 "효과음 CC0 레퍼런스".

### 12-16 · 레벨업 배치 · 도움말 카드 · 팝업/미루 구분
- 레벨업: 메달 → 미루 → 카드(미루 아래 1/4 가림). 항목이 많으면 카드 안에서 스크롤.
- 피버 도움말 카드 없앰. 번개·게이지 탭은 미루 채팅(feverSay), 게이지가 가득 차면 미루가 알림. 100% 번개 탭은 원래대로 바로 시작.
- 에너지 카드: 미루 k05(완충 배터리) + 말풍선, 큰 숫자 + 배터리 10칸, 보조배터리 타일(못 쓸 때 이유).
- 다음 앱 카드: 미루(j07 모으는 중 / d04 살 수 있음) + 앱 아이콘·이름·% + 진행 막대 + 가진 P/가격.
- 방해 금지 토스트 3개 → 미루 채팅(miruOr, 말 못 할 때만 토스트).
- 구분 규칙과 전수 점검표: docs/design/popup-vs-miru.md. 첫 등장 안내·미션 완료·패스 데이터·알림 줄 탭·포인트 탭·사라진 알림도 미루 채팅으로(miruLater 차례 대기, 말 못 하면 원래 방식). QA 훅 __hv, __fvsay, __goalcard, __mq, __rowsay.
- 미루 채팅 한 페이지 = 말풍선 두 줄(ko 28자, en 46자, `lang_line_chars`). 360폭 실측 두 줄. 긴 페이지는 글자당 40ms 더 머문다. cc02787
- 효과음 미디 1차: tools/game-page/sfx_mid.py → docs/design/sfx/*.mid (연쇄 팝 1~7, 코인 틱·롤업, 레벨업, 신기록). 미리듣기 아티팩트 "효과음 미디 시안"(GM 사운드폰트 렌더). 게임 연결은 승인 뒤. a7702b0
- 테스트 APK: android.yml 수동 실행 49725283524, 소스 a7702b0 (ccr-miru-live-pilot). APK 빌드 성공(notification-cleaner-debug 16964629305). 에뮬레이터 점검 실패 2건: ① 처음 설치 터치(라이트·다크) — 타이틀 시작 탭이 touchcancel로 끊김(에뮬레이터 입력, 예전에도 같은 SHA에서 통과/실패 갈림) ② 잔액 점검 Ultra 패스 구매 뒤 "close panel" 18초 초과 — 같은 순서를 로컬 브라우저로 돌리면 정상 닫힘. 원인 미확정, 스크린샷 아티팩트는 이 세션에서 못 받음. 저장소 이름이 graviton94/donotdisturb로 바뀜 — API는 새 이름으로 불러야 한다.
- 에셋 보드 재게시: 대기 0건(ui-celebrate 반영).

### 12-16 · 사운드 패키지 · 미디 수정
- 아티팩트 "방해 금지! 사운드 패키지": 게임 소리 64개를 게임에서 그대로 녹음(합성 효과음 32 · 획득 팝업 13 · 꾸미기 팝 3 · 폰 녹음 12 · BGM 2) + 새 미디 후보. 번호(M01, A03…)로 의견 받기. 번호표 docs/design/sfx/pack-index.json, 녹음 목록 pack-jobs.json, 녹음기 tools/game-page/soundpack_rec.js(QA 훅 `__snd`).
- 미디 미리듣기 고침: mp3 변환 때 silenceremove가 중간 무음까지 지워 레벨업·신기록이 끊겨 들렸다. 이제 끝 무음만 자르고 -3dB로 맞춘다(tools/game-page/sfx_render.sh).
- 연쇄 팝 미디: 귀 아프다는 의견 → Kenney pluck처럼 A4(440Hz) 기준 낮고 짧게. A 칼림바 / B 나일론 기타 두 안.
- 연쇄 팝 = 칼림바(사용자 확정). 게임 적용: tools/game-page/sfx/pop-1..12.ogg(100KB) → build.py가 `__KIT__` 데이터 URI로 넣음 → `kit(id)`가 압축기로 바로 보냄(비트크러셔 우회). 샘플이 아직 안 풀렸으면 예전 합성 팝으로 대신.
- 나머지 효과음 CC0 리뉴얼 새 안 47개: tools/game-page/sfx_kit.py(Kenney CC0 녹음 + GM 미디). 사운드 패키지 페이지에서 번호별 "지금 / 새 안" 비교. 게임 연결은 승인 뒤. 폰 소리(E)는 원래 CC0, BGM(F)은 범위 밖.

## Sound kit v2 in game + new background music (2026-12-16)
- All 47 kit cues now play in game (`sfx.*`, `AQSFX.A.*`, `cb19Sound`): the CC0 sample plays first, and the old synth plays only until the samples load. Parametric cues map their argument to playback rate (chip, mult, coin, drill, beep, wave, payoff, key, reel) or volume (thud).
- A16 key: tick_001 plus click_003, louder. Rapidly repeating cues (chip, coin, reel, key) sit near the old in-game level.
- sfx_kit.py preview fix: `seq()` now normalizes up as well as down. Quiet parametric previews were up to 20 dB too low, which is why A16 sounded tiny.
- New BGM: `tools/game-page/bgm_compose.py` writes MIDI and renders FluidR3 GM (MIT) into seamless ogg loops in `tools/game-page/bgm/` (copied by build.py to `assets/game/bgm/`). The loops are title (84 bpm, music box/harp/strings, 46 s), main (104 bpm F major, marimba/EP/bass/light kit, A A' B A, 74 s) and fever (140 bpm, brass/marimba 16ths/driving drums, 27 s).
- The `BGM` object is now a buffer-loop player with the same API (start/stop/volume/duck). Fever crossfades in while hack mode is live (`BGM.fever(live)` in feverTick). The main loop goes muffled and quieter after 25 s idle. The title buffer is dropped once main starts.
- The old note sequencer and the `__MUSIC__` injection were removed. music.json and music_mid.py remain only as the old score.
- Checks: build ok, i18n ok, playtest no errors, and in-browser title→main→fever→main switching was verified.

## BGM round 2 (2026-12-16)
- Title is now T1 city-pop night (92 bpm, 16 bars, sax over Bbmaj7-A7-Dm7-Cm7 F7, plus a second theme over Gm9-C9-Fmaj7-Dm9). Main keeps its melody and form but uses the T1 band: DX EP / alto sax / vibes leads, Rhodes push-comping, clean guitar 16th cuts, syncopated bass, and 7th/9th chords.
- Fever is liquid drum & bass at 172 bpm, full from beat 1, a seamless 22 s loop, so any fever length works.
- Fever stingers are separate one-shots, not baked into the music: `bgm/fever-in.ogg` is a rising run plus snare roll (2 beats), and the loop's first downbeat is scheduled right after it. `bgm/fever-out.ogg` is a falling run plus low hit; the fever loop tape-stops (playbackRate 1→.25 over .6 s) and the main loop fades back.
- Sketch concepts and the final listening page are in the "배경음 시안 (타이틀·피버)" artifact.
- Fever rewritten as a mood flip (user: no need to follow the lobby chords or instruments). It is now dark cyber electro at 160 bpm in E phrygian (Em-Em-F-F-Em-Em-D-B): saw lead hook, square arps, 16th saw bass, poly-synth off-beat stabs, four-on-the-floor. The stingers were retuned to E/160. The loop plays at gain .55 because it is mastered about 7 dB hotter than the lobby.
- Fever rewritten again as a hard-rock battle cue (a heat-mode feel, original composition) at 168 bpm in E minor. It uses distorted power-chord 8th chugs, a synth brass plus overdriven guitar hook, picked bass, and a rock kit with double-kick runs and strings in the second eight. The stingers are a brass rise in and a brass fall plus power-chord hit out. Loop gain is .8.
- Fever now runs at 190 bpm. Rhythm guitar is real CC0 samples from Karoryfer Black and Green Guitars ("black" staccato and twang, E2-B3). They are power-chord chugs, distorted (two-stage tanh plus cab EQ) and double-tracked in `bgm_compose.py`. Render with `python3 tools/game-page/bgm_compose.py OUT KARORYFER_DIR`; the samples are not committed. There are also chopped 16th poly-synth stabs (gate `x.xxx.x.xx.xx.x.`) with 32nd stutters at each eighth bar's end. The stingers are at 190. Loop gain is .7.

## Title: sunset city-pop look (2026-12-16)
- Sky #6b4bb8 -> #f2709c -> #ffb36b with a horizon glow, one slow cloud layer (transform only), two-layer CSS/SVG skyline at the bottom (almost no window lights).
- Logo white glow; date, footer, home bar white; DnD chip and slide button are translucent white glass; alert cards near-white glass.
- Warm, faint halo instead of the white blob. Pile cards no longer fade (no text bleed); new alert drops a shorter distance.
- "1 alerts" fixed with title_badge_1. Boot screen uses the same sky.
- Painted sky + two skyline strips delivered (tools/game-page/ui/title-bg, magenta keyed); the CSS gradient stays underneath as fallback. Clouds drift layer lowered to .28.
- Round 2: sky zoomed (auto 125%, bottom padded with the image's own glow), sun disk + backlight drawn by .lock-halo behind Miru's waist (top 63%), skyline layers enlarged (far 82%, near 52% of a 40% band). Wide screens (>=10/16) fall back to cover.
- Loading screen (#boot) uses the same painted sky, skyline (::before) and a sun glow behind the SD, so loading -> title reads as one scene.

### 12-16 · 한 판의 재미 + 미루 키우기 계획
- 계획: docs/design/fun-miru-plan.md (판 칭찬 · 미루 도전 · 친밀도/기억/앨범). 시안 아티팩트 "한 판의 재미 + 미루 키우기 · 계획 시안".
- 발주: 미루 발주 보드 N (n01~n08), commissions.json pending mascot-n.
- 코어 요청: lead-queue 14(성장 가이드 값 4종), 15(도전·친밀도 저장).

### 12-16 · 판 칭찬 + 미루 도전 + 친밀도 + 앨범 (구현)
- N 8장(n01–n08) 도착 → 마젠타 키 컷, 480×480(기존 SD와 같은 여백). 원본은 docs/design/ui-assets/_sheets/mascot-n/.
- 판 칭찬: 밀기 응답 한 번에 판정(첫 5·8·12·20연쇄 n06, 오늘 최고 b06, 파동 2단 b04, 스팸에 끊김 n04, 스팸 뚫기 b08, 와일드 b02, 같은 앱 3펑 b01). 20초 간격·종류별 3분. 다른 말이 떠 있으면 건너뜀(미루 채팅 한 칸).
- 미루 도전: 목표 칩 줄 왼쪽 분홍 칩(n01 얼굴 + "12연쇄" / "스팸 1/3" / "안전 3/10"). 하루 첫 접속 또는 배터리 가득 참 때 1개, Lv3부터. 성공 n02 + 하트 3, 배터리 소진 n03, 3번 연속 실패 시 한 단계 쉽게. 탭 = 설명, 길게 = 쉬기.
- 친밀도: 하트(도전 3, 하루 첫 인사 1, 쓰다듬기 1×3, 칭찬 1×5), 10단계(0/5/15/30/50/80/120/170/230/300). 단계 오름 n05 / n07(6+) / n08(9+), 5·10단계 기억 카드. 이름표 "미루 ♥N", 미루 첫 탭 = 친밀도 줄.
- 기억 대사(둘째 날부터 하루 1번, n06): "같이 한 지 N일째", "처음엔 A연쇄였는데 이제 B연쇄".
- 미루 앨범: 메뉴 > 앱 도감 옆. 9칸(첫 연쇄·최고 연쇄·첫 피버·첫 도전·첫 초기화·첫 동기화·7일·기억 카드 1·2), 날짜·숫자, 잠긴 칸은 조건.
- 저장: localStorage `miruBond` (코어 세이브 이전은 lead-queue 15). QA: `window.__bond`.
- 12-16 결정 반영: 도전 칩에서 미루 얼굴 뺌(하트 아이콘 + 목표), 앨범 그림을 SD로만(b06·b09·b04·n02·g05·g06·n07·n06·n08), 도전 성공 배터리는 코어 `claimMiruDare` 연결만 해 둠(lead-queue 15, 없으면 하트만).
- 12-16 추가: 기억 대사 3종(첫 피버·첫 초기화·첫 도전, 하루 한 줄 돌아가며), 도전 성공 전용 소리 `sfx.heart`(A장조 세 음), 새 미루 대사 전부 영·한 말풍선 한 쪽 안에 들어가게 줄임.
- SD 74장 점검: g11·g12·i01~i07·k01·k03 11장이 가는 선·흐린 테두리로 톤이 안 맞음 → 미루 발주 보드 R3로 재발주(commissions.json mascot-r3).
- 12-16 화면 점검: 시트 위에서 미루가 말할 때 맨 아래 버튼이 미루에 가려지던 것(받기 시트 '받기' 등) → 미루가 떠 있는 동안 시트 끝에 200px 여백, 끝까지 밀면 미루 위로 올라옴.

## 12-17 R3 반입 + SD 테두리 통일
- R3 10장 반입: g11·g12·i01~i07·k01 (원본 docs/design/ui-assets/_sheets/mascot-r3/). k03(큰 금별)은 주인 결정으로 기존 그림 유지.
- 74장 전체 테두리 통일: 예전 흰 테두리·뿌연 빛 번짐을 걷어내고, 갈색 바깥선(2.6px) + 같은 두께 흰 테두리(8px, 480 기준)로 다시 두름. 도구 tools/commissions/sd_unify_rim.py (새 그림은 cutout + 480 맞춤 뒤 한 번만 돌림).
- 확인: 빌드, i18n ok, playtest no errors, 게임 화면 미루 말풍선 캡처.

## 12-17 APK 전 점검 (1~4) + 헤더 데이터 지갑

**1 성능**: 새 기능(유대·도전·칭찬·하트음) 전후 비교(f008c6c 대비, CPU ×4, dsf 2): 스와이프 중앙값 100ms 동일, 대기·미루 대사·하트 모두 차이 없음. ×1에서는 스와이프 p95 33ms. ×4 스와이프 지연은 이전부터 있던 것(컨테이너 소프트웨어 GL)으로, 실기기 확인 대상.

**2 에뮬레이터 실패 2건 (a7702b0)**
- ② "close panel 18초 초과"는 패널 닫기 문제가 아니었음. 다음 단계가 찾는 `#sheet.open .speed-benefits`가 패스 화면 개편(fe40329) 때 사라짐. 활성 패스 시트 루트에 `speed-benefits` 클래스를 되살림(직접 자식 스타일 영향 없음). 데스크톱 모드 balance smoke(purchase→reset→verify) 통과.
- ① 타이틀 시작 터치가 touchcancel로 끊김: 끊긴 터치도 이미 58px 넘게 밀었으면 시작. pointercancel은 마지막 pointermove 좌표로, pointer 흐름이 아예 끊긴 경우 touch 흐름으로 판정. 한 번만 시작(중복 방지). CDP 터치로 정상/취소/짧은 탭 3종 확인.

**3 새 설치 첫 흐름**: onbtest를 현행 레벨업 의식(`.l3-ok`)에 맞게 고침 → 통과. 첫 실행부터 98번 스와이프 동안 말풍선 2개 동시 0회. 안내 잠금 중 칭찬·도전·도전칩 없음. 도전칩이 미루 제안보다 먼저 뜨던 것 수정(`miruLater` onSay: 미루가 말할 때 칩과 진행 카운트 시작).

**헤더 데이터 지갑 (사용자 요청)**: 배터리 왼쪽에 데이터 잔액 알약(`#stage-data`, 배터리 폭 따라 자리 맞춤, 누르면 데이터 충전). 보상 카드의 데이터는 이 알약으로 날아가고, 도착할 때 숫자가 바뀜. 패스 일일 데이터는 위에서 떨어지던 토큰 대신 보상 카드("오늘의 패스 데이터")를 먼저 띄우고, 미루 대사는 카드 위 대사 자리에서 말함. 접속 직후 2.5초 동안 이야기 공지(VN)를 미뤄 보상 카드가 먼저 나오게 함.

**4 실기기 체크리스트 (a7702b0 이후)**
1. 타이틀: 노을 하늘·스카이라인, 해가 팝업 뒤(미루 > 팝업 > 해), 밀어서 시작이 한 번에 됨(빠르게·느리게·중간에 손 떼기).
2. 로딩 화면: 타이틀과 같은 하늘·해.
3. 접속 직후: 받을 것(패스 데이터 등)이 있으면 보상 카드가 먼저, 그 뒤 공지. 데이터가 헤더 알약으로 날아가 숫자 증가.
4. 헤더: Lv / 데이터 / 배터리가 겹치지 않음(작은 폰 360dp 포함), 데이터 알약 누르면 충전 화면.
5. 미루 대화: 늘 한 칸, 문장체("오늘 데이터 +260 받음" 같은 말투 없음), 1.2K 같은 숫자가 쪼개지지 않음.
6. 배터리 대사: 20% 이하로 떨어졌을 때만 "앗, 배터리가 거의 바닥이에요!".
7. 칭찬·도전·하트·앨범: 도전칩은 미루가 제안한 뒤에 뜸, 달성 시 하트 소리·진동, 앨범은 SD만.
8. SD 스티커 74장 테두리 통일, R3 10장(g11·g12·i01~i07·k01) 교체 확인.
9. 사운드: 새 효과음 키트(칼림바 연쇄 팝), 타이틀/메인/피버 BGM, 피버 상승·하강 스팅어 분리.
10. 시트: 맨 아래 행이 미루에 가리지 않고 스크롤됨.
11. 패스 결제 → 활성 패스 시트(×8 표시) → 닫기 정상.
12. 프레임: 연쇄·피버·보상 카드 중 끊김 없음(저사양 기기 1대 포함).

## 12-17 타이틀 반복 연출: 중간 동작 발주 + 방향 시안 3종

사용자 판단: 미루가 l1 한 장으로 버티다 l2(펑)로 바로 넘어가고 매번 같은 박자라 어색함 → 4프레임(l1 평범 → l5 비슷한 평범 동작 → l6 "으잉?" → l2 펑). 배경·그림체가 제각각인 건 의도(손대지 않음).
- 발주: 미루 발주 보드 "L5" (전신, l1/l2 원본 첨부, l1과 발 위치·크기 같게). 기본안 l5·l6 + 대안 l5b·l6b. commissions.json pending `title-l5`.
- 시안: `?tlv=A|B|C` (QA 전용, 기본 연출은 그대로). 알림이 2~4개씩 몰려 오고 쉬는 박자가 매번 다름. 그림 바꿀 때 짧은 찌그러짐.
  - A 점점 신경 쓰임: l1↔l5 들썩이다 바빠지면 l6, 이어서 펑.
  - B 무시하다 더블테이크: 끝 직전 l6 → l1(무시) → l6 → 펑. 3판마다 조용한 판(몇 개만 와서 쓸어 치움, 펑 없음).
  - C 회차마다 기분: 조용함(펑 없음) / 짜증(기본) / 폭발(알림 많고 빠름, l6 떨림, 더 큰 흔들림). 같은 기분 연속 없음.
- 임시 프레임(l5 = l1 살짝 기울임, l6 = 반대로 기울임 + ? + 땀방울)은 녹화에만 쓰고 레포에는 넣지 않음. 그림이 오면 tools/game-page/ui/title-loop/에 넣고 고른 방향을 기본으로 바꿈.

### 12-17 L5 발주 다시 씀 (애니메이션 시트)
- 처음 프롬프트는 "l1과 같은 자리·같은 발" 조건이 많아 몸이 거의 안 움직였음 → 3칸짜리 동작 시트 2장으로 교체.
- 시트 1(평범 반복 1-2-3-2-1): 체중 이동·골반/어깨 반대 기울기·고개·팔·머리카락 따라옴.
- 시트 2(반응 4 알아챔 → 5 "으잉?" → 6 터지기 직전) → 기존 l2 펑.
- 받으면: 업스케일 → 칸 자르기 → 발 맞춤 → 흰 테두리 → 루프 연결.
- 12-17 세 번째로 다시 씀: 시트 방식도 어색 → 첨부는 첫 동작(L1) + 캐릭터 마스터 시트, 한 장씩 "다음 프레임" 동작 설명만. f2(평범 2), f3(으잉?), f2b(골라 받기).
- 12-17 f2b 다시 씀: 발끝·무릎 모으기·어깨 움츠림이 겹쳐 어색 → "폰 보다 픽 웃으며 손등으로 입 가림, 상체 살짝 숙임, 한 발 뒤로 가볍게 꼼".
- 12-17 L5 1차 받음: F2·F2B 통과(raw 보관), F3 반려(가방 반대 어깨, 동작 폭 큼). 2차 발주: f3는 f2를 첨부해 이어 그리기, 중간 m1(l1~f2)·m2(f2~f3)는 앞뒤 둘 다 첨부해 딱 중간. 모든 프롬프트에 기물 위치 규칙.
- 12-17 2차 받음: F3·M2 통과(기물 위치 맞음), M1 반려(다리 이미 꼬여 F2와 거의 같음 → l1→f2 튐 못 메움). m1만 "다리 아직 안 꼬임" 명시해 재발주.
- 12-17 3차: M1 통과. L5 5장 모두 받음 → 다음은 잘라내기·발 맞춤·타이틀 루프 연결.
- 12-17 4차: l2(펑) 재발주. 기존 l2는 폰 왼손·가방 오른쪽 어깨라 f3에서 좌우로 뒤바뀜 → 같은 펑 동작, 기물 위치만 맞춤. 첨부: F3 + 현 L2 + 캐릭터 시트.
- 12-17 5차: l2 4차 결과 반려 → f3에서 이어 그리기(옛 l2 첨부 안 함)로 재발주. 예전 F3(팔 뻗은 깜짝)은 f3b로 살려 가방만 고쳐 재발주.
- 다음: 타이틀 랜덤 장면(으잉? / 깜짝! / 킥킥) + 장면별 알림 쌓임·아이콘 움직임 맞춤.
- 12-17 l2 새 그림 반입(사용자 선택): 같은 흰 테두리로 잘라 ui/title-loop/l2.webp 교체. 옛 원본은 raw/L2-old.png. 남은 발주: f3b.
- 12-17 f3b 받음(예전 F3 자세, 가방 왼쪽 어깨로 고침). L5 발주 전부 완료.

### 12-17 타이틀 랜덤 장면 3종
- 미루 7장(m1·f2·f2b·m2·f3·f3b·l2) 반입: tools/commissions/title_frames.py가 l1과 같은 흰 테두리로 자르고 치마단 기준으로 자리 맞춤.
- 매 판 장면을 랜덤(같은 장면 연속 없음, 첫 판은 으잉?):
  - 으잉?: 이상한 알림(scene "huh") 3~4개가 천천히 → 구석 아이콘이 하나씩 고개 갸웃 → m2→f3 → 쌓이다 펑(l2).
  - 깜짝!: 잠잠하다 한꺼번에 폭주 → m2→f3b, 아이콘 전부 들썩 → 큰 펑.
  - 킥킥: 웃긴 채팅(scene "giggle") → 채팅 스티커 통통, f2b 킥킥 → 펑 없이 알림 밀어 치우고 l1로.
- 모든 판 시작: l1 → m1 → f2. 그림 교체는 visibility로(한 장만 그림).
- 알림 문구: docs/design/copy/title-notifications.json에 scene 줄 6개 추가.
- QA: ?tls=huh|startle|giggle 로 장면 고정. 옛 ?tlv=A|B|C 시안과 l5/l6 자리는 삭제.
- 12-17 장면 타이밍 다듬기: 쉬는 그림(l1·f2) 1.5~2.5초, 반응(m2) 약 0.5초, 중간(m1) 0.14초. 오래 서 있으면 l1↔f2로 체중 이동. 으잉?은 흘끗(m2) → 다시 스크롤 → 제대로 봄(m2) → f3, 쌓일수록 떨림. 깜짝!은 정적 후 m2 0.1초 → f3b, 떨림 커짐. 킥킥은 웃긴 채팅 2번에 두 번 킥킥. 한 판 약 10초.
- 제안 발주 L6: 눈 깜빡임 2장(b1=l1, b2=f2). 받으면 눈 부분만 원본에 붙여 0.1초씩.
- 12-17 L6 눈 깜빡임 받음: b1(l1)·b2(f2)는 눈 부분만 원본에 붙여 자름(raw/B1.png·B2.png). l1·f2로 서 있을 때 2.6~4.4초마다 0.1~0.14초 깜빡, 가끔 두 번. 그림 교체 직후 0.5초는 안 깜빡임.
- 12-17 으잉? 장면: 두 번째 m2(손 내리며 "엥?")를 0.5초 → 1.05~1.25초로 늘리고, 알림 폭주는 f3("에엥?") 뒤로 미룸.
- 12-17 타이틀 효과음(그전엔 배경음만): 알림마다 폰 알림음(폭주 땐 솎아서 작게), 아이콘 갸웃 "톡", m2 "엥?", f3 "에엥?!" 올라가는 소리, f3b 깜짝 소리, 채팅 스티커 통통 2번, f2b 킥킥 3음, 펑 직전 부풀기·펑, 킥킥 끝 알림 치우는 소리. 전부 합성음·기존 CC0 폰 소리(TS, mountTitleLoop). 사용자 요청으로 전부 40%(Q)로 낮춰 배경음 밑에 깔리게.
- 12-17 도움말 카드·보상 팝업이 열리면 미루 채팅을 그 아래로(#miru z-index 83). 전에는 채팅이 에너지 카드 보조배터리 줄을 가렸음.
- 12-17 배터리 카드 말풍선 줄바꿈: "한 / 칸씩"처럼 한 글자 단어가 줄 끝에 남지 않게 glue(한 글자 단어 뒤 공백을 붙는 공백으로) + text-wrap:balance. 360·390폭 확인.
- 12-17 타이틀 효과음 다시 뺌(사용자 결정). 타이틀은 배경음만.
- 12-17 한국어 줄바꿈 규칙을 $t·$g 전체에(koGlue, ko만): 한 글자 단어는 다음 단어와 붙이고(한 칸씩·새 앱·더 튼튼), 의존명사(수·때·중·후·뒤·줄·것·적·데·뿐)는 앞 단어에, 가운뎃점은 앞 단어에. 360폭 미루 채팅 폭 전수 측정: 한 글자 단어가 줄 끝에 남는 곳 36 → 2(둘 다 실제로는 페이지가 갈리는 문장). 시트 9종은 원래 0. QA ?noglue로 전 상태.
- 코어 발주 우선순위 정리본: docs/status/lead-handoff-12-17.md.

## 12-17 Copy tone unified (해요체)
- Rewrote 180 non-CSV ko lines (notices, toasts, sheet notes, help) as 해요체 and dropped " · " joins between clauses. Labels, chips and tags keep the noun form and the "·" between listed nouns (진행·재화).
- Prep notes in the shop (shop prep notes, ★ prep notes) now break onto new lines instead of joining sentences with " · ".
- Fake in-game notifications (ads, spam calls, reports) are untouched.
- EN accepted as is via check.py ok (EN still uses "·"; a separate tidy-up later).
- 360px sheet and help card screenshots: no overflow. playtest no errors, onbtest passed.

## 12-17 Video feedback, round 1
- Header quick tiles (fever, DnD, inbox, speed) no longer vanish for the whole score plate. They fade out only while the chain boxes sit on their row (chain, merge, about 1 s) and fade back during the total. The fever rings fade with them. Before: hidden 2.7 s per swipe, so with steady play they never showed.
- Total-count veil now covers the whole shade, header tiles included, and the DOM chips (Lv, battery, data, goal, streak, dare) dim to 40% (body.plate-show). Before: only the area below the goal chip was veiled.
- Effect results read once, on the board: the capsule under the tiles that repeated "app : result!" is no longer fed. "Spam broke the chain" became a board pop next to the stamp (copy: 스팸이 연쇄를 끊었어요!), not a top notice.
- Lead queue item 16 (first-session battery) withdrawn: the user says running out at ~5 min is by design.
- SD Miru talk box pinned to the bottom in every onboarding step: alert_rain and pop no longer lift it to the top (onb-high off). Miru inside or above popups (help cards, level-up, reward popups) stays as it was.
- Miru copy pass (12-17): ~105 CSV lines rewritten to one persona (no -시- toward the player, 히익 only on 9+ chains, full sentences, no forced jokes); ~15 non-CSV Miru lines (dares, PR reactions, DnD) and 9 UI "-세요" imperatives moved to 해요체. Rules added to persona.md. EN accepted as is; EN rewrite is the next step.

## 12/17 영어 대본·줄바꿈
- 미루 대사 영어(CSV 개정 영어)를 새 한국어 대사에 맞춰 다시 씀. 미루 목소리 en.json 16줄 갱신.
- 영어 UI의 " · " 문장 이음 약 100개를 마침표·쉼표·콜론 문장으로 바꿈. 순수 라벨(Reset · Sync 등)은 유지.
- 360px 영어 시트 전수 스크린샷 확인: "1 gifts" → "Gifts waiting: 1", "Backup Files · GB" 줄끝 점 → "&", 패스 해지 문구 중복 정리.

## 12-17 SD 재발주·기기 테스트 원인
- 온보딩 praise 스티커 b03(깜짝) → b02(만세). 대사가 "와, 첫 펑 성공이에요!"로 바뀌어서.
- 재발주 O 2장(commissions.json pending onb-sd-o, 발주 보드 O 카드): o01 알림 와르르(b10 대체), o02 같은 앱 펑(a04 대체).
- 기기 fresh-touch 실패(run 50058170087) 원인은 게임이 아니라 테스트 쪽이 낡은 것:
  1) 12-15 레벨업 연출 개편으로 확인 버튼이 #cer 안으로 옮겨졌는데 테스트는 #l3 안에서만 찾음 → 봇이 첫 레벨업 카드에서 11분간 멈춤 → guide·followupCard·offlineReturn 등 연쇄 실패.
  2) 12-11(c258ee4)부터 시스템 바를 계속 보이게 했는데 테스트는 전체화면(top=0)을 기대함.
  두 검사를 지금 동작에 맞춤. 로컬에서 새 선택자로 버튼 찾기·누르기 → first_level 이동 확인. 기기 재실행은 CI 허락 후.
- O 2장 반입(12-17): o01 → alert_rain, o02 → pop. 원본 docs/design/mascot/cuts-raw/o01·o02.png, 480 맞춤 + sd_unify_rim.
- 12-17 CI run 50078520852 (58beb15): debug·smoke·fresh-touch 라이트/다크 모두 성공. 온보딩 끝까지, 첫 레벨업 다음 대사, 5회 강화, 오프라인 복귀까지 기기에서 통과. 테스트 APK는 artifact notification-cleaner-debug(17128109440).

## 12-18 기기 피드백 16건 (화면 세션 몫)
- 2 타이틀 밀어서 시작/하단 문구 겹침: `.lock-ui` 전체를 시스템 바 높이만큼 올림. 실제 상태 바가 보이면 타이틀의 가짜 시계 줄(.lock-top)과 판 위 가짜 시계를 숨김.
- 8 P 표시: Lv·데이터·배터리와 같은 시스템 캡슐(#stage-p, DOM). 누르면 강화 시트. 스티커 숫자는 이제 획득 순간의 "+N P"만.
- 4 안전 5/10 캡슐: 목표를 말하는 문구("스팸 없이 5/10번" 등), 누르면 미루가 도전 내용을 다시 말함.
- 13 방해 금지 카드 설명: "하루 3번, 위쪽 방해 금지 버튼을 누르면 20초 동안 스팸·전화가 안 오고 자동 정리가 2배 빨라져요".
- 14 강화 줄: 이름+Lv 한 줄, 칩(분당 수입·덱 밖·PRO) 한 줄로 고정.
- 15·7 시간 압박: 상태 바 아래 줄어드는 시간 막대(도전 보라, 피버 주황, 마지막 구간 빨강 깜빡임), 도전 마지막 10초 빨간 알약+테두리 빛, 3-2-1 더 진하게(피버도). 도전 중엔 P 캡슐 숨김.
- 15 도전 결과 카드: 점수 크게, 치운 P·오늘 최고·받은 조각 3칸. 렉 원인이던 전체 화면 blur 제거.
- 3 복귀 정산 카드: 막대는 "얼마나 쌓였나(상한 대비)", 꽉 차면 금색. 버튼 한 계열, blur 제거.
- 12 받기 시트: 모두 받기 히어로, 선물마다 왜(출석·미션·도감…)·언제까지(오늘 자정/이번 주/기한 없음), 광고 보상은 "매일 자정에 다시 채워져요·오늘 N번 남음". 일일 도전 열쇠는 도전 화면으로 뺌. 분·칸 단위 표기.
- 10·11 덱: "추천 덱" 한 번 누르기(코어 deckPreview로 덱 파워 최대 탐색), 앱을 고르면 "자세히 보기"(시너지·강화·효과·지금 수입).
- 5·9·16은 lead-queue 16~18. 6은 미루 발주 보드 P(p01 피버, p02 살 수 있는 앱).

## 12-18 추가 점검 (F7)
- 판 줄 높이 fitRows: 줄 수·도크 위치로 ROWH/CH 계산, 12줄까지 도크 위. 시안 docs/design/mockups/rows-fit-12-18.png. 기기 테스트는 `__rowGeo()`로 실제 줄 위치를 읽음(android-fresh-touch.cjs).
- playtest.js가 타이틀 화면에서 멈춘 채 "no errors"를 내던 문제: `?notitle&noftue&noattend&auto=0`로 열고, 줄 위치는 `__rowAt`, 레벨업 카드는 닫고, 한 번도 판에 안 닿으면 실패로 처리.
- 도전 캡슐 + 연쇄 캡슐이 같이 뜨면 목표 캡슐이 연쇄 캡슐 밑에 깔리던 것: 목표를 연쇄 캡슐 왼쪽(--streak-w)에 둠.
- 영어 말풍선이 "Notifications from the same"에서 끊겨 다음 장으로 넘어가던 것: learn_stack·learn_event 영어를 한 장에 들어가게 줄임.
- 말풍선 줄바꿈 bubbleLines(두 문장이면 문장 사이에서 줄바꿈), 스팸 3줄 이상 b10p 반응, p01 피버·p02 살 수 있는 앱.
- 남은 관찰: 시트 첫 열기 안내(미루, 3.8초)가 상점 아래쪽 구매 버튼 하나를 잠깐 가림. 설치당 1회라 그대로 둠.

## 12/20 리뉴얼 6단계: 피버 원 · 버그 타임
- 변칙 판 → **버그 타임**(Bug Time). 시작 "버그 타임!", 끝 "복구 완료!"(Patched!), 띠 표시 "버그"(Bug). 키 이름은 그대로(lane_twist_go/lane_twist_end/lane_stage), 문구만 바뀜.
- 피버 원: 회전 링 삭제. 옛 디자인(번개 안 액체)을 DOM으로 다시 만듦. 어두운 원 → 번개 속 액체가 물결치며 차오름(fever-full/fever-frame 이미지), 80% 이상이면 번개 지지직, 준비되면 금빛 후광·박동, 피버 중엔 붉은 액체가 빠짐. 숫자는 원 아래 배지.
- 버그 타임 동안: 상단 헤더 뒤 보라 글리치 띠(스캔라인·흐르는 빛·끊기는 막대), 화면 아래에서 올라오는 보라·분홍 글리치 빛, 알약은 어두운 바탕 + 색 번짐 글자 + 벌레 아이콘 + 흔들림. CSS transform/opacity만 움직여 프레임 부담 적음. 동작 줄이기에선 정지.
- 확인: i18n·빌드·growthtest·growthtest2·playtest·onbtest·cttest(첫 2회 ct_sync_gate session_id 비어 실패 → 재실행 2회 통과, 타이밍성) · rush 실제 판.
- 시안: docs/design/mockups/renewal-d-bugtime.png, renewal-d-fever.png
