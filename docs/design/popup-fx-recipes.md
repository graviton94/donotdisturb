# 획득 팝업 배경: 사건별 빛 (12-15)

획득 팝업(`showAcquisition`)은 그동안 사건이 무엇이든 같은 노란 방사형 부채(`.aq-rays`)를 깔았다. 이제는 `opts.fx`로 사건 성격에 맞는 빛을 고른다. 표는 `game.tpl.html`의 `AQFX`에 있다.

- 텍스처는 흰색 마스크(img/ui/fx)이고, 색은 CSS 배경으로 칠한다. 밝은 카드 위에서도 보인다.
- 움직임은 transform과 opacity만 쓴다(레이어 3~5장). 움직임 줄이기 설정에서는 멈춘 채로 보인다.
- 아이콘 가운데는 비워 둔다. 빛은 아이콘 둘레에 둔다.

| fx | 쓰는 사건 | 텍스처 | 아이콘 칸 색 | 미루 |
|---|---|---|---|---|
| spot | 새 앱 | spotlight-cone, floor-pool, motes | 연노랑 | - |
| tier | 새 등급, 첫 앱 | god-rays(약하게), wings, flare4 | 금색 | - |
| stars | ★ 강화 | star-orbit, star-shower, halo | 금색 | k03 |
| bolt | PRO, 보조 강화 | charge-orbit, bolt-a, bolt-c | 파랑 | - |
| charge | 배터리 충전 | charge-frame, charge-orbit, up-arrows | 초록 | k05 |
| card | 이벤트 카드 | card-fan, bokeh-hex | 보라 | - |
| voucher | 교환권 회수 | card-fan(금색), star-shower | 금색 | k06 |
| warp | 속도 패스 시작 | warp-tunnel, rush-streaks | 하늘 | k02 |
| crown | 유료 패스 시작 | crown-glow, light-leak, flare4, sparkle-trail | 금색 | - |
| mut | 변이 연구 | dna-swirl, rift-tear, motes | 보라 | k04 |
| unlock | 해금 | lock-open, shock-ring, twinkle | 연노랑 | - |
| record | 신기록 | podium-beam, floor-pool, stars-3 | 연노랑 | - |

레이어 순서(12-15 사용자 지시): 빛(카드 안 맨 뒤) → 색칠한 정사각 칸(.aq-tile, 불투명) → 아이콘 → 획득 도장. 아이콘 그림의 반투명 바탕 위로 빛이 비치지 않게 칸을 칠한다.

지금 게임에서 연결된 것: spot·tier(앱 구매), stars(★ 강화), bolt(PRO·보조 강화), card(이벤트 카드), warp(속도 패스), crown(유료 패스). charge·voucher·mut·unlock·record는 표에 준비만 되어 있고, 그 흐름이 획득 팝업으로 오면 opts.fx와 opts.miru만 넘기면 된다.

방사형을 쓰는 다른 곳(도감 머리, 일일 도전, 신기록 팝업, 레벨업 부채, 초기화 의식)도 같은 방식으로 바꿀 후보다.

결과물: 아티팩트 "획득 팝업 FX 12종 · 움직이는 결과물". 발주는 12-15에 모두 받음(VFX 21, 패스·모음함 아이콘 8종, 미루 K 6장).
