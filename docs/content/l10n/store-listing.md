# Play 스토어 등록 문구 (한국어 · English)

패러디 앱 이름은 게임 안에서만 쓴다. 스토어 제목, 설명, 스크린샷, 그래픽 이미지, 아이콘, 출시 노트, 광고에는 넣지 않는다. 지금 상태와 신고가 왔을 때 쓸 예비 이름은 [play/brand-check.md](../play/brand-check.md)에 있다. 영문 앱 이름 정본은 `docs/content/l10n/en.json`.

실제 회사 이름은 로그인 방법을 알리는 문장(Google, 카카오)에만 쓴다. 이용자 수, 순위, 수상처럼 확인할 수 없는 말은 쓰지 않는다.

## 한국어

**앱 이름 (30자)**: 방해 금지!: 방치형 클리커

**간단한 설명 (80자)**: 쌓인 알림, 밀면 터진다. 같은 앱끼리 붙여 연쇄를 잇는 방치형 퍼즐이에요.

**자세한 설명**

> 쌓인 알림, 밀면 터진다.
>
> 가상 휴대폰의 알림창을 정리하는 방치형 퍼즐 게임이에요.
>
> 알림 한 줄을 옆으로 밀면 위에 있던 알림이 내려와요. 같은 앱끼리 맞닿으면 터지고, 빈자리로 또 내려와서 연쇄가 이어져요. 어느 줄을 먼저 미느냐에 따라 연쇄가 길어져요.
>
> ■ 피버  
> 연쇄로 번개가 꽉 차면 피버를 켤 수 있어요. 피버 동안에는 배터리를 안 써요.
>
> ■ 덱  
> 시계, 날씨, 메모로 시작해서 앱을 하나씩 늘려요. 지역이나 종류가 같은 앱을 함께 넣으면 수입이 올라요.
>
> ■ 공장 초기화  
> 속도가 느려지면 처음부터 다시 시작해 보세요. 이때 받은 백업파일로 전보다 빨리 커요.
>
> ■ 매일 도전, 매주 순위  
> 일일 도전은 날마다 규칙이 바뀌는 60초 게임이에요. 주간전에서는 알림을 30번 밀어 점수를 겨뤄요.
>
> ■ 미루  
> 휴대폰에 사는 비서 미루가 다음에 할 일을 알려 줘요. 모은 조각으로 알림창 모습도 바꿀 수 있어요.
>
> 배터리는 쉬는 동안 다시 차고, 게임을 꺼 둬도 한동안 수입이 모여요.
>
> 갑자기 뜨는 광고는 없어요. 광고는 보상을 받고 싶을 때만 눌러서 봐요. 뽑기 상품도 없고, 살 때 무엇을 받는지 먼저 보여 줘요.
>
> 로그인 없이 바로 시작할 수 있어요. Google이나 카카오로 로그인하면 새 휴대폰에서도 이어서 해요.
>
> 이 게임은 휴대폰의 실제 알림, 배터리, 설정을 바꾸지 않아요.

## English

**Title (30)**: Do Not Disturb!: Merge Idle

**Short description (80)**: Alerts pile up. Swipe and they pop. An idle puzzle game about long chains.

**Full description**

> Alerts pile up. Swipe and they pop.
>
> An idle puzzle game set on a pretend phone, where your job is to keep the notification shade tidy.
>
> Swipe one alert away and the ones above it drop. When two alerts from the same app touch, they pop, the next ones fall into the gap, and the chain keeps going. Which row you swipe first decides how long it runs.
>
> ■ Fever  
> Chains fill the bolt. Tap it when it's full, and swipes cost no battery until Fever ends.
>
> ■ Deck  
> Start with Clock, Weather and Memo, then add apps one at a time. Apps from the same region or category earn more together.
>
> ■ Factory reset  
> When progress slows down, start over. The backup files you take with you make the next run faster.
>
> ■ Daily and weekly  
> The Daily Challenge is a 60-second game with a new rule each day. In the Weekly Contest you get 30 swipes to post a score.
>
> ■ Miru  
> Miru, the assistant who lives in the phone, points out what to do next. Trade the pieces you collect for new looks.
>
> Your battery refills while you rest, and you keep earning for a while when the game is closed.
>
> No forced ads. You only see one when you tap for a reward. No loot boxes either: you see what you get before you pay.
>
> Play right away without an account. Sign in with Google or Kakao to pick up on another phone.
>
> This game does not change your phone's real notifications, battery or settings.

## 스크린샷 문구

`tools/brand/shots.json`이 원본이다. `node tools/brand/shots.js [포트]`가 실제 게임 화면으로 `docs/design/brand/screens/<언어>/`에 7장씩 만든다.

## 재화 · 핵심 용어 영문

| 한국어 | English |
|---|---|
| 방해 금지! | Do Not Disturb! |
| P (포인트) | P (Points) |
| 데이터 (유료재화) | Data |
| 백업파일 | Backup Files |
| GB | GB |
| 배터리 | Battery |
| 공장 초기화 | Factory Reset |
| 클라우드 동기화 | Cloud Sync |
| 연쇄 / 알림 해일 | Chain / Notification Tsunami |
| 과부하 파동 | Overload Wave |
| 과열 보호 | Overheat Guard |
| 프리미엄 버전 ★ | Premium ★ |
| 프로 버전 | Pro |
| 오버클럭 | Overclock |
| 시간 도약 | Time Warp |
| 수입 부스트 | Income Boost |
| 월간 패스 / 터보 / 울트라 | Monthly Pass / Turbo Pass / Ultra Pass |
| 스팸 문자 / 스팸 전화 | Spam Text / Spam Call |
| 알림 훈련 | Alert Drill |
| 방해 금지 | Do Not Disturb |
| 알림 개근왕 | Never Missed a Ping |
