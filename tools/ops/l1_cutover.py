"""Fail the L1 go/no-go check unless the agreed Play update was seen on a device."""
import argparse
from datetime import datetime, time, timezone
from pathlib import Path
import runpy
from zoneinfo import ZoneInfo


KST = ZoneInfo('Asia/Seoul')
UPDATE_CHECK = datetime(2026, 12, 10, 18, tzinfo=KST)


def cutover_status(cutover, checked_at, play_update_seen):
    if cutover <= UPDATE_CHECK:
        return 'POSTPONE', '현재 전환이 12월 10일 실기기 확인 시각보다 앞섭니다. 새 날짜를 정하세요.'
    if checked_at < UPDATE_CHECK:
        return 'PENDING', '12월 10일 18:00 KST 실기기 업데이트 확인 뒤 다시 판정하세요.'
    if not play_update_seen:
        return 'POSTPONE', '운영 트랙 업데이트 미확인. 앱·Functions·Firestore 규칙의 전환을 함께 미루세요.'
    return 'READY', f'실기기 업데이트 확인. 예정 전환 {cutover.astimezone(KST):%Y-%m-%d %H:%M KST}.'


def main():
    root = Path(__file__).resolve().parents[2]
    date = runpy.run_path(str(root / 'functions/weekly_rank.py'))['L1_FROM']
    cutover = datetime.combine(date, time.min, timezone.utc)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--play-update-seen', action='store_true',
                        help='Set after confirming the production Play update on a physical device.')
    args = parser.parse_args()
    status, detail = cutover_status(cutover, datetime.now(KST), args.play_update_seen)
    print(f'{status}: {detail}')
    return {'READY': 0, 'POSTPONE': 1, 'PENDING': 2}[status]


if __name__ == '__main__':
    raise SystemExit(main())
