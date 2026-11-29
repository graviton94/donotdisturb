# 방해 금지! 확장 앱과 시즌 교환소 설계

출시 카탈로그 66종의 순서·ID·가격은 유지한다. 아래는 검수용 원본 문구다. 기존 AI 팩과 같은 티어를 쓰므로 해당 팩을 상호 배타적으로 대체하는 결정 전에는 출시 목록에 추가하지 않는다. 기본 판 구매 가격은 기존 `max(티어 사다리, 해금 P × 규칙 비율)`을 쓴다. 전체 보유 기록은 유지하고 팩을 내려도 구입을 취소하지 않는다. 첫 12주 캐시를 지키기 위해 출시 13주차 이후부터 검토하고, 레벨 조건은 현재 회차가 아니라 최고 기록으로 연다.

| 팩 | ID | 티어 | 최고 Lv | 권역·분류 | 이름 키 | 알림 키 및 원문 |
|---|---|---:|---:|---|---|---|
| 조용한 책상 | `draft_pocket` | 11 | 128 | 기본·업무 | `#app_draft_pocket` 초안 주머니 | `#note_draft_pocket` 저장만 한 초안이 답장보다 많아요. |
| 조용한 책상 | `desk_sprout` | 11 | 132 | 아시아·일상 | `#app_desk_sprout` 책상새싹 | `#note_desk_sprout` 물 주기 알림이 먼저 시들었어요. |
| 조용한 책상 | `quiet_pair` | 11 | 136 | 글로벌·소셜 | `#app_quiet_pair` 조용한두쪽 | `#note_quiet_pair` 대화방이 조용해서 조용하다고 알려요. |
| 조용한 책상 | `receipt_fold` | 11 | 140 | 서구·금융 | `#app_receipt_fold` 영수증접기 | `#note_receipt_fold` 절약한 금액으로 영수증을 하나 더 샀어요. |
| 밤의 거실 | `glow_loop` | 12 | 146 | 동남아·미디어 | `#app_glow_loop` 반짝반복 | `#note_glow_loop` 자동재생 종료 영상이 자동재생돼요. |
| 밤의 거실 | `moon_checkout` | 12 | 152 | 글로벌·금융 | `#app_moon_checkout` 달빛결제 | `#note_moon_checkout` 장바구니가 취침 시간 연장을 요청했어요. |
| 밤의 거실 | `socket_letter` | 12 | 160 | 기본·업무 | `#app_socket_letter` 콘센트편지 | `#note_socket_letter` 충전선이 부재중 메시지를 남겼어요. |
| 밤의 거실 | `last_replay` | 12 | 168 | 서구·미디어 | `#app_last_replay` 마지막재생 | `#note_last_replay` 오늘의 마지막 영상이 두 번째로 도착했어요. |
| 동기화 항구 | `parcel_fog` | 13 | 176 | 동남아·일상 | `#app_parcel_fog` 안개택배 | `#note_parcel_fog` 배송 기사가 알림만 두고 갔어요. |
| 동기화 항구 | `group_echo` | 13 | 184 | 아시아·소셜 | `#app_group_echo` 단체메아리 | `#note_group_echo` 읽었다는 공지를 전원에게 다시 보냈어요. |
| 동기화 항구 | `byte_bureau` | 13 | 193 | 글로벌·업무 | `#app_byte_bureau` 한바이트청 | `#note_byte_bureau` 백업을 백업한 기록의 서명이 필요해요. |
| 동기화 항구 | `harbor_clock` | 13 | 204 | 기본·일상 | `#app_harbor_clock` 항구시계 | `#note_harbor_clock` 내일의 알림이 오늘 항구에 도착했어요. |

배치는 4개씩, 첫 팩 4 Lv 간격, 그다음은 6~8 및 8~11 Lv 간격이다. 70번째·74번째·78번째 도감 보상은 각각 조각 2/3/4개 후보로 검수한다. 구매에 필요한 P나 패스·유료 재화는 늘리지 않는다. 신규 앱의 고유 경제 효과는 별도 코어/화면 검증 뒤 추가한다.

## 시즌 꾸미기

매 4주마다 테마·카드·칭호·연쇄 색 각 1종, 각각 10/12/14/16조각으로 총 52조각이다. 기존 8종과 독립이다. 장착·보유가 획득량과 순위에는 영향이 없다.

| 키 | 한국어 | 조각 |
|---|---|---:|
| `#cos_season_neon_theme` | 새벽 네온 | 10 |
| `#cos_season_neon_card` | 새벽 표지 | 12 |
| `#cos_season_neon_title` | 첫차 관리자 | 14 |
| `#cos_season_neon_chain` | 신호등 연쇄 | 16 |
| `#cos_season_archive_theme` | 보관실 | 10 |
| `#cos_season_archive_card` | 색인 카드 | 12 |
| `#cos_season_archive_title` | 기록실지기 | 14 |
| `#cos_season_archive_chain` | 인덱스 연쇄 | 16 |

시즌이 끝나면 상설 보관함 가격에 +2조각을 적용한다. 반복 구매나 소유 해제는 없다. v1.7 주 3회 로그인 코호트의 4주 32조각이면 두 종 이상, 주 7회 48조각이면 세 종에 닿고, 84일 이전 기본 148조각 목표는 보존한다. 기본 8종을 다 모은 계정부터 추천하며 보관함 구매를 열기 전 화면에 종료 시각과 이후 가격을 표시한다.
