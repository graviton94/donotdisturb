# 획득 팝업 배경: 사건별 빛 (12-15)

획득 팝업(`showAcquisition`)은 그동안 사건이 무엇이든 같은 노란 방사형 부채(`.aq-rays`)를 깔았다. 이제는 `opts.fx`로 사건 성격에 맞는 빛을 고른다. 표는 `game.tpl.html`의 `AQFX`에 있다.

- 텍스처는 흰색 마스크(img/ui/fx)이고, 색은 CSS 배경으로 칠한다. 밝은 카드 위에서도 보인다.
- 움직임은 transform과 opacity만 쓴다(레이어 3~5장). 움직임 줄이기 설정에서는 멈춘 채로 보인다.
- 아이콘 가운데는 비워 둔다. 빛은 아이콘 둘레에 둔다.

| fx | 쓰는 사건 | 지금 쓰는 텍스처 | 새 발주(VFX 21)가 오면 |
|---|---|---|---|
| spot | 새 앱 | pillar, soft-ring, motes | spotlight-cone, floor-pool |
| tier | 새 등급, 첫 앱 | god-rays(약하게), wings, flare4 | (지금 유지) |
| stars | ★ 강화 | halo, sparkle-burst-gold, stars-3, twinkle | star-orbit, star-shower |
| bolt | PRO, 보조 강화, (충전) | arc-ring, bolt-a, bolt-c, up-arrows | charge-frame, charge-orbit |
| card | 이벤트 카드, (교환권) | card-ghost 부채, bokeh-hex | card-fan |
| warp | 속도 패스 시작 | radial-zoom, rush-streaks, portal | warp-tunnel |
| crown | 유료 패스 시작 | crown-glow, light-leak, flare4, sparkle-trail | (지금 유지) |
| rays | 예전 방사형 (기본값 아님) | ray-fan | - |

다음에 넣을 사건: 변이(dna-swirl, rift-tear, 보라), 해금(lock-open), 신기록(podium-beam). 성장 성공 팝업이 `showAcquisition`으로 오면 그때 연결한다.

방사형을 쓰는 다른 곳(도감 머리, 일일 도전, 신기록 팝업, 레벨업 부채, 초기화 의식)도 같은 방식으로 바꿀 후보다. 신기록 팝업에는 podium-beam, 레벨업에는 wings를 쓴다.

발주: 에셋 보드의 "VFX 21. 획득 팝업 배경"(12종)과 "UI 아이콘. 내 패스 혜택 4종 + 받을 것 모음함 4종", 미루 보드의 K(SD 6장).
