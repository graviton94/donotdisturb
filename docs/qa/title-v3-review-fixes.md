# 온보딩 재검수 · 타이틀 v3

## 1. 수정 범위

| 항목 | 반영 |
|---|---|
| 강조와 칭찬 | HUD, 판, 도크, 다음 행동, 밀기, 칭찬에서 SD를 상자 밖 위쪽 모서리에 둔다. 강조와 스티커, 스티커와 이름표는 서로 반대쪽에 둔다. 인사·세계관·전환·후속은 가운데 전신이다. |
| 로딩·타이틀 | 하늘·라벤더 낮 색을 공통으로 사용한다. 로딩은 SD와 흰 카드에 진행 막대·팁을 보여 준다. 타이틀은 상태바, 방해 금지 표시, 로고·날짜, 가짜 알림, 전신 미르, 밀어서 시작으로 구성한다. `notitle`은 잠금 화면 DOM을 만들기 전에 분기한다. 키보드나 보조 기술로 시작 버튼을 실행할 수도 있다. |
| 추천 버튼과 알림 | 추천 버튼에서 아래로 끌면 기존 알림창 드래그를 쓰고, 제자리 탭만 추천을 실행한다. 짧은 진행 알림은 추천 버튼 위쪽을 기준으로 배치한다. 수령할 보상이 하나면 영문은 “Claim 1 reward”를 사용한다. |
| 카드와 안내 | 레벨업 SD는 목록과 확인 버튼 사이의 여백에 맞춰 줄이거나 숨긴다. 시트·팝업을 열면 맥락 안내의 손가락과 SD를 숨기고, 닫힌 뒤 현재 조건을 다시 확인한다. 구매 감사 A는 완료 카드 곁의 독립 흐름이다. |
| 가격 | 월간·터보·울트라 가격 버튼은 가격과 30일·일일 환산가가 각각 한 줄인 예외다. 기존 금액·구성은 유지한다. |
| 꾸미기 | 교환소의 타이틀·복장 탭은 8종의 미리보기만 제공한다. 배경은 실제 잠금 화면, 복장은 잠금 화면과 대화 탭에서 볼 수 있다. 배경 이미지와 FX는 같은 cover 변환을 쓰며, 저사양은 입자 수를 절반으로 줄이고 움직임 줄이기에서는 정적인 빛만 남긴다. |

## 2. 검수 위치

| 항목 | 재현 |
|---|---|
| 잔상·영어 다음 버튼 | `/index.html?notitle&novn&onb=next&lang=en` · `__titleV3.state().title`이 false, 온보딩은 next |
| 타이틀·로딩 | `/index.html?lang=ko` 또는 `?lang=en`. 로딩에서 낮 잠금 화면으로 전환한 뒤 시작 영역을 옆으로 민다. |
| SD | `?notitle&onb=hud_points`, `?notitle&onb=dock_reward`, `?notitle&onb=praise` |
| 레벨업 | `?notitle&onb=progress` 또는 화면 세션의 5해금 상태. 긴 목록에서 확인 버튼 위에 SD가 올라오지 않는지 확인한다. |
| 알림창 끌기 | 기존 `tools/game-page/paneltest.js` 그대로. 390×844에서 (200, 165)로 시작하는 아래 끌기가 추천 실행 없이 알림창을 열어야 한다. |
| 시트 위 보상 안내 | 온보딩 완료 뒤 받기함에 보상이 있는 상태에서 다른 시트를 열고 닫는다. 열린 동안 손가락과 SD가 숨고, 닫은 뒤 보상이 남았을 때 안내가 다시 나온다. |
| 배경·복장 | 교환소 **타이틀·복장** 탭. 브라우저에서는 `__titleV3.preview('title_bg_winter_bus_stop')`, `__titleV3.preview('alli_outfit_raincoat', 'talk')`, `__titleV3.close()`로도 확인할 수 있다. `?titlelow`로 저사양 모드, 기기의 동작 줄이기 설정으로 정적 조명을 확인한다. `__titleV3.state()`는 현재 미리보기·FX 모드·입자 수를 반환한다. |

## 3. 타이틀 방향의 상충 기록

화면 브랜치 `ccr-9efafd3c-bh5fdz`의 `4ca6821`, `docs/status/screen.md` 「12/4 타이틀 방향 변경 (사용자)」는 키아트 유지로 적혀 있다. 이번 대화에서 전달받은 §2의 직접 요청은 낮 잠금 화면 v3 적용과 키아트 제거다. 구현은 이번 요청을 사용했고 시안 원본은 브랜치에 함께 병합했다. [화면 시안과 결정 기록](../status/screen.md)

## 4. 원본

- 화면 브랜치 `ccr-9efafd3c-bh5fdz`의 `6c8d6c5`, `docs/status/screen.md` 「12/4 lead 978883c 검수」. [화면 검수 원본](../status/screen.md)
- 같은 브랜치의 `2a2c987`, `docs/design/cosmetics/title-bg/fx.json` 입자 정의와 `preview.html`의 합성 참고. `754a547`의 `docs/design/cosmetics/outfit/f/`와 `docs/design/ui-assets/cos-outfit-sd/`에 복장 이미지가 있다. [배경 FX](../design/cosmetics/title-bg/fx.json) · [미리보기 원본](../design/cosmetics/title-bg/preview.html)
- `docs/design/mascot/persona.md` 「SD 미르 vs 기본 비율 미르」의 12/4 낮 타이틀·로딩 결정. [구성 원본](../design/mascot/persona.md)
