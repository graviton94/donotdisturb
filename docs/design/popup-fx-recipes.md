# 획득 팝업 배경: 사건별 빛 (12-15)

획득 팝업(`showAcquisition`)은 그동안 사건이 무엇이든 같은 노란 방사형 부채(`.aq-rays`)를 깔았다. 이제는 `opts.fx`로 사건 성격에 맞는 빛을 고른다. 표는 `game.tpl.html`의 `AQFX`에 있다.

- 텍스처는 흰색 마스크(img/ui/fx)이고, 색은 CSS 배경으로 칠한다. 밝은 카드 위에서도 보인다.
- 움직임은 transform과 opacity만 쓴다(레이어 3~5장). 움직임 줄이기 설정에서는 멈춘 채로 보인다.
- 아이콘 가운데는 비워 둔다. 빛은 아이콘 둘레에 둔다.

| fx | 쓰는 사건 | 텍스처 | 아이콘 칸 색 | 미루 |
|---|---|---|---|---|
| spot | 새 앱 | spotlight-cone, floor-pool, motes | 연노랑 | - |
| tier | 새 등급, 첫 앱 | god-rays(약하게), wings, flare4 | 금색 | - |
| stars | ★ 강화 | halo, star-shower, stars-3, twinkle | 금색 | k03 |
| bolt | PRO, 보조 강화 | 번개가 번쩍임(strike): strike-v·strike-fork 좌우, bolt-cluster, strike-flash 섬광 | 파랑 | - |
| charge | 배터리 충전 | arrow-big 좌우가 계속 위로 밀어올림(push) 메인, arrow-stream, beam-up, 어두운 초록 무대 | 초록 | k05 |
| card | 이벤트 카드 | card-fan, bokeh-hex | 보라 | - |
| voucher | 교환권 회수 | card-fan(금색), star-shower | 금색 | k06 |
| warp | 속도 패스 시작 | warp-tunnel, rush-streaks | 하늘 | k02 |
| crown | 유료 패스 시작 | crown-glow, light-leak, flare4, sparkle-trail | 금색 | - |
| mut | 변이 연구·체험 | dna-swirl 가운데(helix) 메인, mut-sparkle, 어두운 보라 무대 | 보라 | k04 |
| unlock | 해금 | lock-open, shock-ring, twinkle | 연노랑 | - |
| record | 신기록 | podium-beam, floor-pool, stars-3 | 연노랑 | - |

레이어 순서(12-15 사용자 지시): 빛(카드 안 맨 뒤) → 색칠한 정사각 칸(.aq-tile, 불투명) → 아이콘 → 획득 도장. 아이콘 그림의 반투명 바탕 위로 빛이 비치지 않게 칸을 칠한다.

지금 게임에서 연결된 것: spot·tier(앱 구매), stars(★ 강화), bolt(PRO·보조 강화), card(이벤트 카드), warp(속도 패스), crown(유료 패스), charge(배터리 충전 아이템), mut(변이 연구·변이 체험), voucher(교환권으로 ★·변이 배정), unlock(레벨업 화면에 새로 열린 게 있을 때, 예전 원뿔 부채 대신), record(신기록 ×2 팝업, 예전 회전 광선 대신).

규칙(12-15): 회전(spin·orbit)은 쓰지 않는다. 빛 레이어는 제목 위쪽에서 사라지게 마스크를 걸고(.aq-fx2), 제목·설명에는 카드색 테두리 빛을 둘러 읽히게 한다. 번개·화살표·DNA 전용 세로 텍스처는 VFX 22(fx-popup2)로 받아 bolt·charge·mut에 적용했다(12-15).

방사형을 쓰는 다른 곳(도감 머리, 일일 도전, 신기록 팝업, 레벨업 부채, 초기화 의식)도 같은 방식으로 바꿀 후보다.

결과물: 아티팩트 "획득 팝업 FX 12종 · 움직이는 결과물". 발주는 12-15에 모두 받음(VFX 21, 패스·모음함 아이콘 8종, 미루 K 6장).

12-15 추가: 번개·충전·변이·유료 패스는 아이콘 뒤에 어두운 무대(AQSTAGE, 위→제목 앞에서 사라짐)를 깐다. 유료 패스 빛은 그라데이션 색(레이어 색 칸에 linear-gradient). 상단 작은 제목은 이벤트 색 알약.

## 효과음 (AQSFX)
- 종류마다 `AQSFX.A[kind]`가 팝업이 열릴 때 한 번 울림(기존 공용 badge 대체). `AQSFX.B`는 대안이며 아티팩트에서 비교.
- spot 3음 차임 · tier 바람+화음 · stars 별 3번 · bolt 번개+쿵 · charge 차오름+딩 · card 넘김+두 음 · voucher 도장+종 · warp 워프 · crown 금관 팡파르 · mut 꿀렁 음계+방울 · unlock 딸깍+차임 · record 두구두구+화음 · rays 딩동.
- 최대 피크 0.63 이하(클리핑 없음), 길이 0.3~1.1초.
