> 보관용. 12/20 화면 f7d1fd36에서 이미 연결된 작업을 반복하지 않는다. 현재 지시서는 docs/status/lead.md 맨 위를 따른다.

# 독립 화면 세션에 보내는 작업 지시서

당신은 모바일 게임 「방해 금지!」의 화면과 Android 연결을 담당합니다. 과거 대화 없이 이 문서로 시작하세요. 플레이어는 알림 줄 하나를 밀어서 같은 앱끼리 닿게 하고, 폭발과 낙하 연쇄로 포인트를 얻습니다. 이번 목표는 **어느 줄을 왜 밀지 스스로 판단하고 결과를 이해하게 하는 것**입니다. 미루(Miru)는 기회만 알려 줍니다. 자동으로 수를 두거나 보상을 만들어 내지 마세요.

## 1. 출발점과 소유권

저장소 graviton94/donotdisturb. git status 후 git fetch origin ccr-9efafd3c-bh5fdz. 화면 브랜치 ccr-9efafd3c-bh5fdz에서 작업하고 git merge-base --is-ancestor e55a14e5b38e271f698832f0e18101d773e1ee37 HEAD로 기준 포함을 확인하세요. 당시 ccr-miru-live-pilot에도 같은 기준을 올렸습니다. 코어 구현 03ae5fc5, 인계 e55a14e5입니다. 더 최신인 작업을 되돌리거나 덮지 마세요. ccr-balance-port는 후속 개발 중이므로 통합 요청 전에는 병합하지 마세요.

수정 범위는 tools/game-page, 화면 생성물, 필요한 Android 호스트 연결과 화면 검증, docs/status/screen.md입니다. core, 시뮬, 서버, 가격과 패스, 원본 데이터는 변경하지 마세요. CI·APK·AAB·배포·PR은 별도 요청 전 금지. 커밋마다 [skip ci]. 미루 일러스트의 입체 움직임과 계절 의상은 별도 작업으로 남겨 두세요.

## 2. 읽을 순서

아래 경로는 모두 화면 브랜치 e55a14e5 기준입니다. git show e55a14e5:경로 로 열 수 있습니다.

1. docs/status/lead.md 「12/18 화면 세션 요청」 1~4와 docs/status/lead-queue.md 1~24에서 완료한 코어 범위를 확인하세요.
2. docs/balance/api-changes.md 「12/18 판 선택·성장 안내·미루」 §1~3의 필드와 예외를 따르세요.
3. docs/balance/play-choice-12-18.md §1~4에서 새 게임 30시드 단순 선택/힌트 수입 비율 68.19%의 의미를 확인하세요. 후반 덱의 보장 수치는 아닙니다.
4. docs/content/star-labels.v1.json byId·deck·copy와 star-copy.v1.json premium_version을 참조하세요.

## 3. 구현 순서

- 본편 9~12줄. nextRefill[0]은 이번 밀기의 첫 물리 폭발, [1]은 다음 밀기의 첫 물리 폭발 보충 앱입니다. 둘을 동시에 떨어지는 줄처럼 그리지 마세요. 예고 앱이 터지면 같은 앱이 연속 보충되고 첫 줄은 ×10입니다. 메모 Lv10은 추가 한 쌍을 예약합니다. 빈자리와 중단에 따라 달라지므로 실제 판은 beats와 state를 쓰세요. 예고가 없는 패턴과 도전에서는 숨깁니다. 겹샌드위치는 7개입니다.
- boardGoal 목표의 진행·완료를 보여 주세요. 같은 회차 id 증가 때만 자동 지급 1칸을 알리고 추가 청구는 하지 마세요. spamHeatPermille=100이면 감액 10%, 스팸 직접 제거는 면제입니다. 본편 표시가 도전으로 새지 않아야 합니다.
- nextActions의 deck·upgradeAll·star·mutation과 bestUpgrade, resetAdvice, runRecords, setProgress를 연결하세요. costP=0이어도 currency와 cost를 확인하세요. 유료·티켓 소비와 환생은 확인 뒤 실행합니다. starDisplay.chance는 효과 확률이며 강화는 확정입니다. rankForStar 영수증 fromRank/toRank/paidP는 실제 응답을 씁니다.
- 패스는 activeIncomeBonusPermille과 offlineTimePermille을 분리하세요. 실시간 수입과 부재 인정 시간이 다릅니다. 도전 점수는 기준 초과 10배당 +1000점입니다. L1 순위는 서버·앱·검증기를 새 UTC 주에 함께 바꾸기 전까지 섞지 마세요. 이번에 배포하지 않습니다.
- Android 호스트에서 claimMiruDare(now)는 성공 확정 직후 한 번, recordMiruBond(event,now)는 hello·pat·praise·dareFailed 때 호출하고 변경 시 저장하세요. 실제 지급은 응답으로만 표시합니다. 성공당 하트 3과 배터리 1칸, 하루 최대 3회, 8분 간격입니다. miruBond와 miruDareReward를 읽고 기기 하트를 다시 더하지 마세요.

## 4. 검수와 회신

python3 tools/game-page/build.py 후 개발 서버 --growth-v1에서 /api/growthFixture?kind= 뒤에 ticket, trial, research, voucher, syncRelease, challenge, setFire를 하나씩 새로 넣어 검증하세요. setFire는 id 2를 밉니다. 360px 한·영, 동작 줄이기, 기존 온보딩·판 읽기·방전·동기화 회귀를 확인하세요. 화면과 실제 지급이 다르면 계산을 화면에서 보정하지 말고 재현 상태와 응답을 알려 주세요. docs/status/screen.md 상단에 커밋, 검증한 환경, 통과·실패·미확인, 코어에 필요한 것을 적어 회신하세요.

## 5. 후속 세트 작업은 통합 후

이 지시서가 있는 ccr-balance-port의 docs/balance/api-changes.md 「세트별 플레이」와 docs/balance/set-play.md §1~3을 읽어 두세요. e55a14e5에는 setPlay가 없습니다. 후속 통합 전에는 필드가 없으면 숨기고, 통합 후 첫 후보로 방어의 재사용까지 남은 수와 연속 폭발 준비 표시를 연결하세요.
