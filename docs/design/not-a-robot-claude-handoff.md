# 「로봇이 아닙니다」 Claude 인계

기준 저장소는 `graviton94/donotdisturb`, 기준 브랜치는 `ccr-balance-port`, 기준 커밋은 `f56129763d77b60510b977ca338a1e6ff691ff5b`다. 2026-12-05 JY 요청과 이 Codex 세션의 마지막 합의를 정리했다. **구현 보류. 다음 산출물은 개발 제안과 검수 계획이다.**

## 1. 읽을 순서

1. 이 문서 §2–3에서 추천안과 사용자 결정을 읽는다. 본편의 3×3 방해 기물 합의가 초기 20초 히든 판 제안에 우선한다. 이번 개발 제안의 범위는 본편 기물이다.
2. [3컷 시안 원본](ui-assets/not-a-robot/storyboard-original.png)을 연다. 왼쪽부터 판의 인증 줄, 퍼즐, 해제와 연쇄다. 이 세션에서 처음 보여 준 1536×1024 PNG를 그대로 넣었다.
3. §4–6의 상태 전이, 정산 조건, 검수표를 읽고 §7의 기준 SHA 소스와 테스트를 확인한다. 보상·등장·간접 제거는 검증할 후보로 남긴다.
4. Claude는 추천안 1개, 미확정 항목의 판단 근거, 코어와 화면의 경계, 계측 결과 형식, 테스트 계획을 먼저 제출한다. 구현은 그 제안이 승인된 뒤 진행한다.

## 2. 추천안 1개

**후반 본편에 한 줄짜리 인증 잠금이 등장한다.** 강화로 스팸이 줄어든 뒤 드물게 등장하는 다음 티어의 방해 기물이다. 카드의 「로봇이 아닙니다」 체크박스를 누르면 같은 화면 위에 3×3 인증 카드가 열린다. 배터리나 잠금 아이콘 그림의 조각 8개와 빈칸 하나가 있다. 빈칸과 변을 맞댄 조각만 그 칸으로 밀 수 있다. 완성 후 「확인」을 누르면 인증 줄이 사라진다. 「나중에」는 본편으로 돌아가는 동작이며, 진행 중인 퍼즐을 이어서 열 수 있다.

원본 시안의 **날씨 / 인증 잠금 / 날씨**에서는 성공 시점에 날씨 두 줄이 아직 양옆에 있으면, 인증 줄이 사라진 뒤 두 줄이 붙어 기존 규칙으로 연쇄를 정산한다. 퍼즐을 닫은 동안 둘 중 하나가 이동했으면 현재 판에 맞춰 처리한다. 인증 보상은 퍼즐 성공으로 결정하고, 연쇄는 실제 접촉과 기존 합치기 규칙으로 결정한다.

## 3. 합의와 미확정

| 구분 | 내용 |
|---|---|
| 합의 | 본편의 연쇄 차단 줄이다. 인증 줄 자체를 스와이프로 제거할 수 없고, 플레이어는 다른 줄을 계속 밀 수 있다. 인증 때문에 추가 P·배터리·피버 차감이 생기지 않는다. 직접 풀지 않을 때의 손해는 해당 접촉에서 연쇄가 끊기는 수준이다. |
| 합의 | 플레이어가 3×3 그림 슬라이딩 퍼즐을 직접 푼다. 닫고 나중에 이어 풀 수 있다. 시간 제한은 없다. 진짜 사람 판별, 외부 인증 요청, 인증을 위한 개인정보 수집은 없다. |
| 합의 | 직접 성공 보상은 인증 한 건당 한 번이다. 해제 시점 실제 판을 기존 연쇄 규칙으로 정산한다. 간접 제거에는 직접 풀이 보상이 없다. |
| 예시 | 시안의 `Lv28` 및 `배터리 +2`, 배터리 그림, 연결된 날씨 두 줄은 설명용이다. 실제 해금 레벨·보상량·미술을 확정하지 않는다. |
| 미확정 | 해금 시점, 등장률, 스팸과의 동시 등장, 인증 최대 수, 보상의 종류·양, 피버·방해 차단 강화가 어디에서 어떻게 인증을 간접 제거하는지. 첫 실험은 판당 한 줄로 시작하는 후보를 권한다. |
| 미확정 | 공장 초기화·클라우드 동기화에서 열린 인증이나 퍼즐 배치를 버릴지 이관할지. 어떤 정책을 택해도 이전 회차 요청으로 현재 회차가 변경되거나 보상이 지급되면 안 된다. |
| 후보 | 입문 그림은 최단 경로 3~5수, 후반은 6~9수. 난이도는 풀이 시간과 이탈을 짝 비교한 뒤 정한다. |

도트가 검증한 예시는 `A C F / D B □ / G E H` → `A B C / D E F / G H □`다. 빈칸과 상하좌우로 붙은 타일을 하나씩 교환하는 BFS에서 **최단 5수**다. 움직이는 조각 순서는 `F → C → B → E → H`다. 이 인계에서 동일한 상태와 이동 규칙으로 BFS 결과를 다시 확인했다. 글자는 검수용 표시다. 실제 퍼즐은 한 그림의 조각을 보여 준다.

## 4. 상태 전이와 정산

| 현재 상태 | 계기 | 다음 상태와 처리 |
|---|---|---|
| 인증 없음 | 등장 조건 충족 | **잠김·닫힘.** 회차와 인증에 각각 안정적인 식별자를 부여하고, 퍼즐의 초기 배치를 기록한다. 기존 판의 다른 조작 가능 여부를 확인한다. |
| 잠김·닫힘 | 해당 인증 열기 | **잠김·열림.** 같은 인증의 마지막 타일 배치를 표시한다. |
| 잠김·열림 | 유효한 인접 타일 이동 | **잠김·열림.** 타일 하나를 교환하고 배치를 갱신한다. 허용되지 않는 이동에는 피드백을 주고 상태를 유지한다. |
| 잠김·열림 | 닫기 | **잠김·닫힘.** 타일 배치를 보존한다. 본편의 다른 줄은 계속 조작할 수 있다. |
| 잠김 | 앱 재시작 | 저장에 유효한 회차와 인증이 있으면 마지막 배치로 재개할 수 있다. 자동으로 카드를 열지 여부는 화면 제안에 포함한다. |
| 잠김·열림 | 확인, 퍼즐 미완성 | **잠김·열림.** 인증·판·보상 상태를 유지한다. |
| 잠김·열림 | 확인, 코어에서 퍼즐 완성 검증 | **직접 성공으로 종료.** 현재 판에서 인증 줄을 제거하고, 보상을 한 번 지급하고, 새로 붙은 이웃을 기존 규칙으로 정산한다. |
| 잠김 | 유효한 간접 제거 | **간접 제거로 종료.** 직접 풀이 보상은 0회다. 피버 등 제거 수단의 일반 연쇄 정산은 정책 후보에 명시한다. |
| 잠김 | 공장 초기화·클라우드 동기화로 회차 교체 | 새 회차에 이전 요청이 적용되지 않는다. 퍼즐 이관 여부는 정책 확정이 필요하다. |
| 종료 또는 다른 회차 | 재전송·중복 확인·오래된 버튼 콜백 | 상태나 보상에 추가 변화가 없다. 현재 상태를 반환해 화면을 동기화한다. |

**리뷰 결론.** 식별자는 행 위치와 분리한다. 새 회차에서 행 번호가 재사용되어도 같은 인증으로 해석되지 않도록 회차 식별자와 인증 식별자를 함께 검사한다. 타일 이동의 배치 버전 또는 동등한 방법으로 지연된 입력을 검증한다. 접촉 판정에는 요청이 처리되는 시점의 판을 쓴다. [Engine.kt 새 판 행 ID 초기화 L680–689](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L680-L689)

직접 성공과 피버 제거는 같은 종료 전이를 공유한다. 코어가 직렬화한 상태에서 먼저 유효하게 확정된 종료만 적용한다. 직접 성공의 **인증 제거·1회 보상·연쇄와 판 상태는 하나의 원자적 정산**이다. 성공 응답을 화면이 받았는데 저장에 보상만 남거나, 인증만 지워지고 연쇄가 빠지는 상태를 허용하지 않는다. 저장 전 종료, 응답 유실, 동일 요청 재전송은 기존 저장 경계와 함께 설계한다. 화면은 코어가 반환한 확정 결과를 표시한다.

인증 수를 한 줄로 제한해도 계속 플레이할 수 있다는 보장은 별개다. 등장 후보는 본편에서 조작 가능한 일반 줄을 남겨야 한다. 이후 보충·연쇄·스팸이 겹쳐도 인증 때문에 막히는 상태에는 진입하지 않도록 검사한다. 배터리 부족으로 원래 불가능한 스와이프는 이 판 잠김과 구분한다.

## 5. 밸런스 짝 비교

같은 시드, 시작 진행 상태, 덱, 행동 정책으로 스팸 필터 강화 전후를 짝지어 비교한다. 기존 기준판과 인증 후보판을 같은 방식으로 비교해 필터의 체감 효과와 새 기물의 영향을 분리한다. 프로필과 구간별로 표본 수와 차이를 함께 낸다.

| 지표 | 측정과 판정 |
|---|---|
| 100스와이프당 전체 연쇄 차단 | 성공한 본편 스와이프 100회 기준으로 스팸·인증 등 모든 원인의 차단을 합산한다. 같은 스와이프의 차단 한 건을 중복 집계하지 않고, 원인별 내역도 보존한다. 필터 강화 후 전체 차단이 줄어드는지 확인한다. |
| 무행동 판 | 배터리·잠긴 연출을 제외하고 본편 입력이 가능한 순간에 인증 외의 유효한 수가 0인 상태를 센다. 인증 때문에 발생한 사례의 목표는 0이다. |
| 풀이 시간 | 열림부터 성공까지 실제 퍼즐을 조작할 수 있었던 시간을 합산해 중앙값·P90과 표본 수를 낸다. 닫혀 있던 시간, 백그라운드와 연출 대기는 분리한다. |
| 이탈률 | 퍼즐을 연 인증 건을 분모로, 같은 관측 창에서 미완료로 끝난 비율을 비교한다. 일시 닫기 후 재개, 간접 제거, 앱 세션 이탈, 관측이 끝날 때 미완료를 구분한다. |

## 6. 검수표

| 검수 | 합격 조건 |
|---|---|
| 등장·일반 입력 | 인증 줄 직접 스와이프가 제거·추가 차감으로 이어지지 않는다. 다른 줄 조작은 정상이고, 끊기는 연쇄는 인증을 건너는 접촉뿐이다. |
| 퍼즐 생성·입력 | 제공한 모든 퍼즐을 풀 수 있고, 제안한 최단 수 범위에 든다. 한 번에 인접 타일 하나만 이동하며, 미완성 배치는 성공 처리되지 않는다. |
| 닫기 → 판 변경 → 재개 | 타일 배치가 유지된다. 성공 시 확인한 현재 이웃이 합쳐지는 경우만 기존 연쇄를 정산한다. |
| 재시작 | 활성 퍼즐과 타일 배치를 일관되게 복원한다. 직접 성공 직전과 직후에 종료해도 제거·보상·연쇄는 함께 보존되거나 함께 복구되며, 복원 후 추가 지급이 없다. |
| 성공·피버 경합 | 직접 성공 우선과 간접 제거 우선의 요청 순서를 각각 검증한다. 종료와 제거는 한 번뿐이며 간접 제거가 먼저 확정되면 직접 풀이 보상은 0회다. |
| 중복 확인·늦은 요청 | 연타, 응답 유실 후 재전송, 이미 종료된 인증과 다른 회차의 ID를 보내도 판·보상·연쇄가 중복 변경되지 않는다. |
| 초기화·동기화 | 각각 열린 상태·닫힌 상태·직접 성공 직후를 검증한다. 채택한 이관 정책을 따르며 새 회차에서 이전 요청이 실행되지 않는다. |
| 판 잠김·밸런스 | 인증으로 인한 무행동 판 0건을 검증한다. 동일 시드 대조표에서 필터 강화 전후 차단·무행동·풀이 시간·이탈률을 함께 판정한다. |

## 7. 원본 레퍼런스

- **이 Codex 세션**의 마지막 「진짜 구글 휴먼인증 같은 퍼즐」 피드백, 3×3 직접 풀이 제안, 3컷 시안 답변, 다음 세션용 개발 제안 프롬프트, JY의 최종 리뷰가 결정의 출처다. 이 문서에 합친 최신 내용과 저장소 상대경로의 [3컷 원본 PNG](ui-assets/not-a-robot/storyboard-original.png)를 함께 전달한다.
- **Neal.fun의 I’m Not a Robot**은 익숙한 확인 UI에서 검사 난이도가 바뀌는 연출 리듬을 참고한다. [원본](https://neal.fun/not-a-robot/)
- **코어 처리**는 기준 SHA의 일반 스와이프와 실제 접촉 검사, 피버 시작, 스팸 전화 응답·차단을 먼저 읽는다. [Engine.kt `swipe` L1039–1054](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L1039-L1054) · [연쇄 낙하 L1152–1179](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L1152-L1179) · [`startFever` L368](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L368) · [`answerCall` L1033–1037](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L1033-L1037) · [전화 차단 보상 L1097–1103](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L1097-L1103)
- **저장 경계**는 코어 스냅샷과 저장 코덱, Android의 브리지·원자적 로컬 쓰기와 클라우드 교체, 공장 초기화·동기화 진입점을 확인한다. [WebSession.kt 저장 L1103–1106](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/WebSession.kt#L1103-L1106) · [Save.kt `SaveCodec` L28–48](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Save.kt#L28-L48) · [GameBridge.kt 로컬 저장 경로 L35–42](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/app/src/main/java/com/graviton94/notificationcleaner/GameBridge.kt#L35-L42) · [브리지 잠금 L157](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/app/src/main/java/com/graviton94/notificationcleaner/GameBridge.kt#L157) · [원자적 저장 L625–639](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/app/src/main/java/com/graviton94/notificationcleaner/GameBridge.kt#L625-L639) · [클라우드 저장 적용 L392–397](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/app/src/main/java/com/graviton94/notificationcleaner/GameBridge.kt#L392-L397) · [Engine.kt 공장 초기화 L709](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L709) · [동기화 L837](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/main/kotlin/com/graviton94/notificationcleaner/core/Engine.kt#L837)
- **관련 테스트**는 전화 제거, 충돌과 연쇄 작업량 상한, 피버·스팸 필터, 저장 호환·복구의 기존 검수 사례다. [CoreRulesTest.kt 전화 제거 L428](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/test/kotlin/com/graviton94/notificationcleaner/core/CoreRulesTest.kt#L428) · [스팸에 의한 판 잠김 L781–797](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/test/kotlin/com/graviton94/notificationcleaner/core/CoreRulesTest.kt#L781-L797) · [연쇄 작업량과 제거 중복 L799–825](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/test/kotlin/com/graviton94/notificationcleaner/core/CoreRulesTest.kt#L799-L825) · [ProgressionV3Test.kt 필터와 피버 L88–100](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/test/kotlin/com/graviton94/notificationcleaner/core/ProgressionV3Test.kt#L88-L100) · [SaveRecoveryTest.kt 호환과 복구 L15–34](https://github.com/graviton94/donotdisturb/blob/f56129763d77b60510b977ca338a1e6ff691ff5b/core/src/test/kotlin/com/graviton94/notificationcleaner/core/SaveRecoveryTest.kt#L15-L34)

검증 범위는 기준 SHA의 소스와 테스트 위치, 원본 시안, 예제 BFS다. 새 기물의 게임 동작, 실제 보상·등장 수치, §6의 검수는 구현 전 상태다.
