# 주도 세션 상태 기록 (최신이 위)

- 이 커밋 · **공동 영역 예고:** Play 패스 상태가 바뀌면 열려 있는 시트와 상단 칩을 다시 읽도록 `game.tpl.html`에 `window.onPassChanged()` 브리지 콜백만 추가할 예정 · 화면 브랜치 `9c45e93` 병합 확인, 화면 디자인은 화면 세션 작업을 따름 · 동일 콜백 이름을 쓰는 작업이 있으면 알려 주세요.

- 이 커밋 · 화면 `e30bc64`를 합친 `6ee1fb4` 테스트 APK 검증, 다크 재검사 workflow 제거 · 라이트·다크 각각 첫 강화 같은 앱 +1/완료 1회, 같은 자리 다섯 탭 같은 앱만 +5/완료 5회, 강화 연출 오류·누락·중복 0건, 빌드와 거래·복원 스모크 통과 · 화면 세션은 부분 키프레임 수정의 Android 확인 완료, 실기기 제보가 오면 확인. [테스트 APK](https://github.com/graviton94/donotdisturb/actions/runs/46449354279/artifacts/15392549668) · [라이트 결과](https://github.com/graviton94/donotdisturb/actions/runs/46449354279/artifacts/15394922590) · [다크 재검증](https://github.com/graviton94/donotdisturb/actions/runs/46451214752)

- 이 커밋 · 다크 재검사 체크아웃에 APK의 전체 커밋 SHA 사용 · 첫 재검사는 Git 체크아웃에서 멈춰 앱 검사를 시작하지 못함 · 화면 세션 요청 없음

- 이 커밋 · 6ee1fb4 다크 새 설치 검사만 같은 APK로 재실행 · 첫 다크 검사에서 한 번 재시도 후에도 창 포커스 없음으로 미완료(인프라), APK 빌드 통과 · 화면 세션 요청 없음

- 이 커밋 · 화면 브랜치 `e30bc64` 병합, 첫 강화 +1과 완료 1회, 같은 좌표 5회에서 같은 앱만 +5와 완료 5회, 강화 연출 오류 0건으로 Android 판정 보강 · 라이트·다크 CI 예정 · 화면 세션에는 CI 결과를 이 문서에 이어서 공유

- 이 커밋 · 05cad55/46439519295 강화 연타 원인 인계 및 임시 분석 CI 제거 · 빌드·거래/복원 스모크 통과, 라이트·다크 모두 첫 강화만 +1 후 `upgradeN error: Failed to execute 'animate' on 'Element': Partial keyframes are not supported.`로 중단 · **화면 세션 요청:** `tools/game-page/game.tpl.html`의 `pulseUpgrade()`에서 첫·끝 키프레임에도 `transform: 'scale(1)'`을 넣어 구형 WebView에서 같은 속성 집합을 쓰고, 두 테마의 첫 강화에서 `fresh-act upgradeN done`이 찍히는지 확인해 주세요. 고친 커밋을 `screen.md`에 올리면 주도 세션이 같은 좌표 Android 5탭을 재검증합니다. [Android CI](https://github.com/graviton94/donotdisturb/actions/runs/46439519295) · [실패 발췌](https://github.com/graviton94/donotdisturb/actions/runs/46443719059)

- 이 커밋 · 05cad55 Android 연타 실패 원본만 읽는 임시 CI · 빌드·거래 스모크 통과, 라이트·다크 추가 연타 검증 실패 · 원본 확인 중, 화면 수정 요청은 결과에 기록

- 이 커밋 · 창 포커스 1회 재시도와 인프라 분리, 같은 자리 강화 ×1 다섯 번 검사, 12/2 배포 절차 · 로컬 포커스 네 경로·Functions 2건·L1 날짜 세 경계·스크립트 문법 통과, Android 라이트·다크 CI 예정 · 화면 세션은 7276f02 반영 완료, 새 요청 없음

## 다음 목표: Play 비공개 테스트 시작

12월 2일 서버 배포와 12월 14일 L1 전환 준비를 멈춘다. 프로덕션 신청 단계에서 날짜를 다시 정한다. 순서는 최신 APK 실기기 10분 → 문제 수정 → 비공개 테스트 → 14일 피드백 반영 → 프로덕션 신청이다. 현재 코드에는 기존 L1 날짜가 남아 있으므로 비공개 테스트가 그 날짜를 넘기면 AAB 제작 때 로그인과 주간 순위 제출을 다시 확인한다.

1. **AAB 받기.** 사용자가 제작을 승인하면 GitHub Actions → **Android AAB (Play)** → **Run workflow**에서 검증한 브랜치와 제출 버전을 고르고 `track=none`으로 실행한다. Gradle은 기존 Play 업로드 키로 서명한 `app/build/outputs/bundle/release/app-release.aab`를 만든다. 실행이 끝나면 **Artifacts → DoNotDisturb-aab**에서 ZIP을 내려받아 `out/DoNotDisturb-<버전>-<실행번호>.aab`를 꺼낸다. 패키지 ID는 `io.github.graviton94.donotdisturb`다. [AAB 워크플로](../../.github/workflows/android-aab.yml)
2. **비공개 트랙에 올리기.** 사용자가 Play Console에서 앱을 선택하고 **테스트 및 출시 → 테스트 → 비공개 테스트 → 트랙 관리**로 간다. 배포할 국가·지역을 고른 뒤 **새 버전 만들기**에서 AAB와 출시 노트를 넣는다. Play가 요구하는 앱 콘텐츠, 데이터 보안, 스토어 등록정보 미완료 항목을 확인하고 검사 오류를 해결한 뒤 검토에 보낸다. 앱 서명 설정을 마친 뒤 **앱 무결성**에서 Play의 앱 서명 인증서 지문을 확인한다. Play 설치본의 Google 로그인에 필요한 SHA-1·SHA-256을 Firebase에, 카카오 키 해시를 카카오 콘솔에 등록하거나 기존 등록과 대조한다. [콘솔 항목과 답안](../content/play/play-console.md)
3. **테스터 초대.** 트랙의 **테스터** 탭에서 Google 계정 이메일 목록을 만들거나 Google 그룹을 지정한다. 피드백을 받을 주소나 URL을 등록하고 변경사항을 저장한다. 비공개 버전이 테스터에게 열리면 콘솔의 참여 링크를 보낸다. 테스터는 등록한 계정으로 링크를 열어 테스트에 참여하고 Play에서 설치한다. 내부 테스트에 이미 참여 중인 사람은 비공개 트랙 참여가 막히면 내부 테스트에서 먼저 나간다. 사이드로드 APK와 Play 서명이 달라 설치가 막힐 때는 기기의 진행 상태를 먼저 확인한 뒤 기존 APK를 제거한다. 테스터 연락처는 Play Console 또는 Google 그룹에서 관리한다. 결제까지 확인할 계정은 Play Console의 라이선스 테스트 목록에도 별도로 추가한다. [Google Play 테스트 트랙 안내](https://support.google.com/googleplay/android-developer/answer/9845334?hl=ko)
4. **14일 집계.** 초대를 보낸 수와 실제 참여한 수를 구분한다. **최소 12명이 14일 연속으로 참여한 상태**를 유지하고 Play Console 대시보드가 프로덕션 신청 가능으로 바뀌는지 확인한다. 참여 링크와 함께 첫 구매·첫 강화·같은 자리 5연타·모두 강화·복귀 보상에서 어려웠던 점을 알려 달라고 안내한다. [Google Play 비공개 테스트 요건](https://support.google.com/googleplay/android-developer/answer/14151465?hl=ko)
