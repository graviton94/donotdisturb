# 효과음 CC0 레퍼런스 → 미디 메모

장면별 CC0 레퍼런스를 듣고 분석한 결과와, 우리가 미디로 찍을 때의 메모. 레퍼런스는 그대로 쓰지 않는다.

- 출처: Kenney Interface/Digital/Impact Sounds (CC0, 사람이 만듦), SFXMint CC0 샘플 (CC0, AI 생성 — 직접 넣으면 Steam AI 공개 필요, 참고만).
- 들어 보기: 아티팩트 "효과음 CC0 레퍼런스".

## 블록 연쇄 팝 · 콤보

- 들리는 것: 짧은 플럭이 기본이에요. 어택 5ms, 길이 60~80ms. 콤보가 오를수록 한 칸씩 높아져야 손맛이 납니다.
- 미디: 마림바나 셀레스타 단음, 16분음표 길이. 콤보마다 펜타토닉으로 한 칸씩 올려요: C6 D6 E6 G6 A6 C7 D7. 아래에 아주 짧은 노이즈 클릭(10ms)을 겹쳐 '톡' 하는 앞소리를 만들어요.
- 레퍼런스: pluck_001 (K), drop_002 (K), cartoon-pop-01 (M), ready-pop-01 (M), retro-game-combo-08 (M)

## 코인 · 점수 올라가는 틱

- 들리는 것: 틱은 10~60ms로 아주 짧고, 위에 맑은 벨이 얹혀요. 점수 올라가기 소리는 음이 계속 올라가요.
- 미디: 점수 롤업 12번에 맞춰 글로켄 A6에서 시작해 2반음씩 올려요. 마지막 칸은 한 옥타브 위 + 짧은 C 장화음. 틱마다 하이햇 클로즈를 아주 작게 겹쳐요.
- 레퍼런스: tick_001 (K), glass_001 (K), ready-coin-04 (M), coin-dropped-on-wooden-table-01 (M), score-count-up-01 (M), gem-collect-01 (M)

## ×2 찬스 · 도장 쾅

- 들리는 것: 저음 펀치(F2 근처)가 30ms 안에 올라오고 0.2초 안에 사라져요. 금속판 소리가 붙으면 '찍혔다'는 느낌이 나요.
- 미디: 킥 + 팀파니 F2 한 번, 동시에 브라스 스탭 C5·E5·G5(8분음표 짧게). 뒤에 크래시를 0.3초로 잘라 붙여요. 전체 길이 0.4초 이내.
- 레퍼런스: impactPunch_heavy_000 (K), impactPlate_heavy_000 (K), impact-slam-35 (M), short-video-impact-01 (M), reveal-impact-01 (M)

## 신기록

- 들리는 것: 잭팟 차임은 C4→G4→C5→A5→C6처럼 3초 동안 계속 올라가는 아르페지오예요. 끝에 길게 울리는 화음이 남아요.
- 미디: 글로켄·벨 아르페지오 C5 E5 G5 C6 E6 G6 C7 (16분음표, 120bpm), 이어서 C 장화음을 1.5초 서스테인. 아래에 코인 틱을 32분음표로 깔면 발라트로처럼 '쏟아지는' 느낌이 나요.
- 레퍼런스: confirmation_002 (K), casino-jackpot-chime-01 (M), game-show-win-01 (M), feedback-achievement-39 (M), tada-04 (M)

## 레벨업 · 메달

- 들리는 것: 파워업은 C4에서 F#4까지 계단처럼 올라가고, 팡파르는 G-C-G로 크게 열어요. 둘 다 1.5초 안팎.
- 미디: 브라스 G4 C5 E5(8분음표) → G5를 2박 길게. 아래에 팀파니 롤 1박을 크레셴도로. 메달 쾅에 맞춰 크래시 + 심벌 스웰. 마지막에 셀레스타 C7 반짝 하나.
- 레퍼런스: powerUp7 (K), threeTone1 (K), retro-game-power-up-31 (M), trumpet-fanfare-05 (M), feedback-celebration-08 (M)

## 잠금 풀림

- 들리는 것: 자물쇠는 클릭 두 번(약 260ms, D#5→G#5)으로 끝나요. 유리 깨짐은 쨍한 고음이 길게 남아요.
- 미디: 노이즈 클릭 2개(40ms 간격) + 금속 핑 B6 하나 → 0.1초 뒤 글로켄 G6→C7 두 음 상승. 항목이 여러 개면 한 칸씩 반음 올려요(지금 코드의 sfx.coin 상승과 같은 구조).
- 레퍼런스: impactMetal_light_002 (K), switch_003 (K), door-lock-01 (M), electronic-door-lock (M), glass-crack-41 (M)

## 보상 카드 · 획득

- 들리는 것: 카드 넘김은 0.2초 '휙', 반짝임은 C8에서 F#6으로 내려오며 1초쯤 퍼져요.
- 미디: 셀레스타 하강 C7 G6 E6 C6 (32분음표) + 하프 글리산도 한 번. 카드가 뜰 때 짧은 화이트노이즈 스윕(0.15초, 하이패스)을 앞에 둬요.
- 레퍼런스: maximize_006 (K), glass_003 (K), paper-fabric-card-flip-06 (M), sparkle-pop-pickup (M), short-magic-sparkle (M)

## UI 탭 · 열기 · 닫기 · 토글

- 들리는 것: 10~150ms, 귀에 남지 않을 만큼 짧아요. 열기는 위로, 닫기는 아래로 움직여요.
- 미디: 탭: 우드블록 E6 단음 30ms. 열기: 마림바 C6→G6. 닫기: G6→C6. 토글 켜기/끄기: 같은 음을 옥타브만 바꿔요. 볼륨은 다른 효과음의 절반.
- 레퍼런스: click_001 (K), toggle_002 (K), close_001 (K), select_003 (K), back_001 (K), short-ui-modal-03 (M), ui-toast-08 (M)

## 실패 · 에너지 부족

- 들리는 것: 0.2초 안팎의 낮은 소리(G2, F2), 음이 평평하거나 내려가요. 날카로운 사각파는 피곤해요.
- 미디: 둥근 신스(사인+약한 삼각) E4→C4 두 음 하강, 각 80ms. 에너지 부족은 그 뒤에 아주 작은 '휴' 노이즈를 붙여 부드럽게. 반복해도 짜증 나지 않게 0.25초 이내.
- 레퍼런스: error_004 (K), error_006 (K), lowDown (K), feedback-error-01 (M), ui-low-battery-04 (M), feedback-fail-04 (M)

## 피버 · 해킹 모드

- 들리는 것: 라이저가 1초 동안 G2→C3로 올라가고, 끝에서 에너지가 터져요.
- 미디: 신스 라이저 1마디(피치벤드 +12) + 16분음표 아르페지오가 함께 올라가요. 끝 박에 킥 + 리버스 심벌 → 피버 BGM 레이어 진입. 피버 중에는 팝 소리를 한 옥타브 올려요.
- 레퍼런스: phaserUp3 (K), zapThreeToneUp (K), transition-riser-01 (M), energy-burst-01 (M), fire-electric-zap-36 (M), sci-fi-scan-01 (M)

## 공장 초기화 · 클라우드 업로드

- 들리는 것: 글리치(끊기는 소리) → 빠른 데이터 틱(고음, 20개 이상) → 저음 붐(F2·G2) 순서예요.
- 미디: 비트크러시 글리치 0.5초 → 32분음표 고음 틱 F#7 1마디(점점 빠르게) → 팀파니·서브 붐 F2 + C 장화음 패드 2초. 클라우드 업로드는 틱 대신 상승 아르페지오로 바꿔 구분해요.
- 레퍼런스: glitch_002 (K), phaserDown2 (K), minimize_005 (K), transition-glitch-08 (M), data-processing-01 (M), logo-reveal-01 (M), cinematic-boom-01 (M), magic-scifi-portal-32 (M)

## 돌발 이벤트 · 전화 · 알람

- 들리는 것: 벨소리는 짧은 멜로디(D5 E5 G4)를 반복, 초인종은 두 음(C7→G5), 알림은 높은 두 음(E7·F7)이에요.
- 미디: 전화: 마림바 E5 G5 E5 G5를 2번 반복(우리 게임만의 벨). 알람: E7·F7 트릴 0.4초. 문자: 벨 C7→G6 두 음. 실제 휴대폰 소리와 헷갈리지 않게 음색을 장난감처럼.
- 레퍼런스: question_002 (K), bong_001 (K), impactBell_heavy_000 (K), office-ringtone-01 (M), door-doorbell-01 (M), ready-alert-04 (M), service-bell-01 (M)
