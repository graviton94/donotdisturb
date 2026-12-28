# 코어 독립 검토 · 기준 808d1175

## CORE-A / X5 준비

python3 scripts/plan-dnd-smoke.py로 현재 android.yml smoke의 입력 경로를 확인하고 API 26·33·36의 별도 격리 대상 JSON을 출력한다. 기존 smoke와 같은 debug APK, balance-fixture.json, SMOKE_PLAYWRIGHT를 쓴다는 전제다. 장치 1대마다 새 이미지가 필요하다. focus는 수동 추가 관측 항목이며 기존 smoke 성공만으로 확인할 수 없다. API26은 구버전 저장 복원 후 종료·재시작, 33은 알림 거부 후 복귀, 36은 가장자리 터치와 자리 비움 시간을 확인한다. 이미지 제공 여부, SDK 설치·실행은 미검증. 추가 CI나 태그 없음.

## CORE-D / 회귀

기존 OldPhoneTest의 상수 풀 검사와 제곱근 대조, SaveRecoveryTest의 봉투·무작위 손상, RankReplayTest의 요일별 검증, LiveEconomyTest의 주간 중복 검사를 유지한다. ResumeBoundaryTest에서 교차 사례를 추가했다.

1. 매번 checked 저장 후 동일 행·시각 12입력의 획득량과 보드 전체 일치.
2. 자정 직전/정각 출석 후 시각 역행과 다시 복원에서 이중 지급 없음. UTC 경계 변경 없음.
3. 연도 경계 두 주의 정산 기록이 잘린 원본에서 이전 저장으로 복구된 뒤에도 중복 수령 차단.
4. 버전 없는 1025자리 P를 checked 형식으로 두 번 옮겨 끝자리까지 보존.
5. 순위 입력의 음수와 Long 양극단 거절.

Gradle -p core test의 XML 합계는 추가 전 530건, 추가 후 535건 모두 통과. 새 시험만 따로 실행해도 5건 통과. JVM 시험이며 실기기·서버 정산 증거는 아니다.

## 저장 읽기 CPU 표본

JDK 21, Groovy 3.0.22, economy-sim installDist 뒤 아래처럼 실행한다. 같은 시드 17의 시작 보드와 파싱 부하용 8배 복제 보드만 쓴다. 후자는 행 ID가 중복되므로 실제 플레이용이 아니다. 100회씩 7묶음 중 첫 두 묶음을 제외한 호출당 스레드 CPU 중앙값이다.

```sh
java -Xmx384m -cp "$GRADLE_HOME/lib/groovy-3.0.22.jar:tools/economy-sim/build/install/economy-sim/lib/*" groovy.ui.GroovyMain tools/economy-sim/save-profile.groovy
```

|행|기존 v1 바이트 / µs|checked v2 바이트 / µs|
|---|---|---|
|7|606 / 164|682 / 514|
|56|3574 / 223|3650 / 469|

v2는 Save.kt의 JSON 재직렬화와 무결성 확인이 추가된다. 두 크기 모두 v1보다 비용이 컸다. v2의 큰 입력이 작은 입력보다 빠르게 나온 단일 JVM 표본이라 비용이 크기에 비례한다고 볼 수 없다. 버전 간 비교이며 코드 최적화나 기기 지연 개선은 주장하지 않는다. 무결성 검사는 유지한다.

## DT1 후속 · c293f3f3 통합 후 로컬 합성

기존 52235297014 결과는 Dots 최종 조회에 따라 debug·smoke 성공, X3·X4·Fresh touch 두 테마 실패다. 하네스를 바꾼 뒤에는 CI·AVD를 실행하지 않았다.

- CHROMIUM_PATH에 로컬 Chromium을 지정해 node scripts/test-fresh-ceremony.cjs 실행. 320×640 합성 화면 7건과 기존 강화 진입 조건 6건 통과. 준비된 #cer의 .l3-ok 또는 button.go만 입력한다. 가림·비활성·대기 상태에서는 뒤쪽을 누르지 않는다. 두 앱 이상 활성화와 한 앱 maxN≥5 등 실제 진입 조건을 유지했다. 화면이 원인이었다는 가설과 실제 5회 입력 성공은 별도 확인 대상이다.
- python3 -B scripts/test-dnd-evidence.py 3건과 python3 -B scripts/test-dnd-emulator.py 4건 통과. X3는 확인창 닫힘, 부트 화면 숨김, __mrest의 started 또는 vn을 합성 6조건으로 대조했다. 실제 카드 가독성과 전환은 재시험 전이다.
- X4는 앱이 꺼진 20초 동안 FA-SVC의 이벤트 유사 행 수를 기록한 뒤 단일 앱 PID를 확인한다. 시작 전 수치를 빼거나 미귀속 행을 무관 처리하지 않는다. 실제 거부 동작과 새로운 off 증거가 필요하다. DB 대조는 메모리 SQLite 합성 표만 사용했다. 추후 승인된 격리 환경에서 GMS와 앱 DB를 구분하고 스키마를 먼저 확인한다. app_id 열이 있는 표의 대상 패키지 행 수만 구간별 비교하며 없는 표·열·권한은 미확인으로 남긴다. 기기 DB, 실제 계정, 이벤트 원문에는 접근하지 않았다.
