# 타이틀 반복 연출 발주 (12-10)

연출은 코드로만 한다. 글자는 넣지 않는다.

1. 폰 보는 미루(T1)가 페이드인한다.
2. 말풍선 스티커(확성기, 알람)와 번개 소음 스티커가 튀어나온다.
3. 놀란 미루(T2)로 바뀐다.
4. 미루가 페이드아웃한다. 1~4를 반복한다.

T1과 T2는 같은 자리에서 겹쳐 바꾸므로, 크기와 발 위치가 같아야 한다.

공통 규칙은 RENEWAL.md를 따른다.
- 발주는 ChatGPT에만 낸다.
- 첨부는 캐릭터 시트 한 장뿐이다.
- 배경은 마젠타 `#FF00FF`로 한다.
- 흰 테두리와 글자는 넣지 않는다.

받은 그림은 `miru_cutout.py in`으로 처리한다.

## 순서
같은 대화창에서 1 → 2 → 3 → 4 순서로 낸다. 2는 1이 나온 뒤 "방금 그림과 같은 카메라"로 이어서 낸다.

## 1. T1 폰 보는 미루 (풀 일러스트)
```
Use the attached character sheet as the only reference for Miru. Follow it exactly: face, hair, ribbons with alarm-clock ornaments, hooded jacket, sailor ribbon, skirt, sneakers, headphones, backpack, colours.

Draw ONE full-body illustration of Miru, standing, whole body from head to sneakers visible, nothing cropped.
Pose: relaxed, absorbed in her phone. She holds a WHITE smartphone with the amber bell emblem sticker on its back in both hands at chest height, looking down at the screen with a small content smile. Weight on one leg, the other foot slightly forward. Backpack on one shoulder.
Framing: tall portrait 1:2. Miru centred, top of her head at about 8% from the top edge, soles of her sneakers at about 95% from the top edge. Straight-on camera at chest height, no perspective tilt.
Style: same anime cel shading as the sheet — flat base colour, one shadow step, highlights; gradients only in the hair. Keep the sheet's line weight.
Background: solid flat magenta #FF00FF everywhere, including every gap between hair strands, arms and fingers. No floor shadow, no props, no effects, no text, no white outline around her.
```

## 2. T2 깜짝 놀란 미루 (풀 일러스트, 1번 다음에 같은 대화창에서)
```
Same character, same camera, same framing and same size as the previous image: top of head at about 8%, soles at about 95%, centred, 1:2 portrait. Her feet must stay in the same place so the two images can cross-fade.

Pose: hugely exaggerated cartoon shock, as if a phone alarm just blasted next to her ear. Eyes wide as round swirly @_@ circles with tiny pupils, mouth a big open O, eyebrows shot up, a few sweat drops. Shoulders hunched up, both arms flung up in surprise, the WHITE phone with the bell sticker jumping out of one hand just above her fingers. Hair and ribbons flicked upward by the jolt. Knees slightly bent, both feet still on the ground.
Everything else as before: same outfit and colours, same cel shading, solid flat magenta #FF00FF background including all gaps, no floor shadow, no effects, no text, no white outline.
```

## 3. 소음 스티커 묶음 (한 장에 6개)
```
Use the attached character sheet only for its colour palette and line style. Do not draw Miru.

Draw ONE sheet of 6 separate anime-style sticker effects, arranged in a 3×2 grid with wide empty space between them, each about the same size:
1. A round comic speech bubble with a short tail; inside, a bold amber megaphone icon blasting, with three small sound arcs.
2. A spiky shout speech bubble (jagged star edge) in pale yellow; inside, a ringing amber alarm clock with motion marks around the bells.
3. A big yellow zig-zag lightning bolt "noise" mark, thick dark outline.
4. A smaller pair of crossing lightning bolts, orange and yellow.
5. A burst of 5 short radiating "shock" lines with a tiny star, dark ink with amber fill.
6. Three wavy vibration marks (like a phone buzzing), dark ink.
Style: flat cel colours, thick dark brown outlines (#2B2118), no gradients, no shading beyond one step. Colours only amber, yellow, orange, pale yellow, white, dark brown, a little red #FF3B30. No purple, no pink, no magenta inside the stickers.
Background: solid flat magenta #FF00FF. No text, no letters, no numbers, no white sticker border.
```

## 4. SD a05 재발주 (폰 뒷면 흰색)
지금 a05는 폰 뒷면이 검은색이다. 정본에서 폰은 흰 케이스에 종 스티커가 붙어 있다.
```
Use the attached character sheet as the only reference for Miru.

Draw ONE chibi SD sticker of Miru, waist-up, same proportions as the SD figure on the sheet.
Pose: she holds a WHITE smartphone up in one hand, back of the phone facing the viewer, and taps its screen with the index finger of her other hand. Curious little smile, mouth slightly open, small "tap" lines near the fingertip. The phone back is white with a small black camera module at the top corner and the amber bell emblem sticker with a red #FF3B30 badge in the middle. The phone is never black.
Framing: square 1:1, Miru centred, waist cut by the bottom edge.
Style: same cel shading and line weight as the sheet. Background: solid flat magenta #FF00FF including all gaps. No text, no white outline.
```

## 받은 뒤
- T1·T2는 `miru_cutout.py in`으로 처리한 뒤 1080×2160으로 맞춘다. 두 장을 겹쳐서 발 위치가 같은지 본다.
- 스티커 묶음은 6개로 자르고, 각각 흰 테두리를 두른다.
- a05는 480×480으로 줄여 같은 이름으로 바꿔 넣는다.
