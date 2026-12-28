"""X4. Fresh, disposable, Firebase-enabled debug AVD only.
python3 scripts/android-consent.py --fresh-avd emulator-5554
Leave the form unanswered until prompted. Exit 2 means incomplete, not passed.
This examines SDK logs, not packets. Do not use an AVD shared with other apps.
"""
import argparse
import json
import re
import sqlite3
import tempfile
import time
from pathlib import Path
from dnd_emulator import Device, PKG, require

EVENT = re.compile(r'logging event|event logged|uploading (?:data|events?|bundle)|'
                   r'successful upload|uploading data|network upload|sending event|'
                   r'event recorded|saving event|logging .*event:', re.I)
STATE = re.compile(r'analytics=(on|off|waiting)\b')
GMS_DB = '/data/data/com.google.android.gms/databases/google_app_measurement.db'
APP_DBS = '/data/data/' + PKG + '/databases/'


def on_screen(tabs):
    """The consent SDK keeps more than one WebView. Only one attached to the screen can take the player's answer."""
    shown = []
    for tab in tabs:
        try:
            place = json.loads(tab.get('description') or '')
        except ValueError:
            continue
        if place.get('attached') and place.get('visible') and not place.get('empty') and place.get('width', 0) > 0:
            shown.append((tab, place))
    return shown


def tap_point(place, spot):
    """Page position in CSS pixels to a point on the display. None when it would fall outside that WebView."""
    x, y = spot['x'] * spot['dpr'], spot['y'] * spot['dpr']
    if not (0 < x < place['width'] and 0 < y < place['height']):
        return None
    return round(place['screenX'] + x), round(place['screenY'] + y)


def event_rows(path, table, where='', args=()):
    """Row count, or None when the layout is not the one we know. None never counts as zero."""
    db = sqlite3.connect(path)
    try:
        columns = {r[1] for r in db.execute('PRAGMA table_info(' + table + ')')}
        need = {'app_id'} if table != 'messages' else {'type'}
        if not need <= columns:
            print('unknown layout', table, sorted(columns))
            return None
        return db.execute('SELECT count(*) FROM ' + table + where, args).fetchone()[0]
    finally:
        db.close()


def measured(device):
    """Events the measurement service holds for this app: its own per-app counters, not log text. Needs adb root."""
    def pull(remote, folder):
        if device.shell('ls', remote, check=False) != remote:
            return None
        local = Path(folder) / 'm.db'
        for end in ('', '-wal', '-shm'):
            if device.shell('ls', remote + end, check=False) == remote + end:
                Path(str(local) + end).write_bytes(device.adb('exec-out', 'cat', remote + end))
        return local

    counts = {}
    for attempt in range(3):   # the service may be writing while we copy
        try:
            for name, remote in (('service', GMS_DB), ('app', APP_DBS + 'google_app_measurement.db')):
                with tempfile.TemporaryDirectory() as folder:
                    file = pull(remote, folder)
                    for table in ('events', 'raw_events', 'queue'):
                        # No store yet means nothing stored. The control in run() proves that we look in the right place.
                        counts[name + '.' + table] = 0 if file is None else \
                            event_rows(file, table, ' WHERE app_id=?', (PKG,))
            with tempfile.TemporaryDirectory() as folder:
                file = pull(APP_DBS + 'google_app_measurement_local.db', folder)
                counts['app.messages'] = 0 if file is None else event_rows(file, 'messages', ' WHERE type=0')
            break
        except sqlite3.DatabaseError as exc:
            print('measurement copy', attempt + 1, type(exc).__name__)
            counts = {}
            time.sleep(2)
    print('Measured for our app', counts)
    return counts


def none_measured(counts, when):
    # "events" keeps a lifetime counter for every event name, so it alone must be readable.
    require(counts and None not in (counts['service.events'], counts['app.events']), 'Measurement layout unknown ' + when)
    require(not any(counts.values()), f'Events measured {when}: {counts}')


def inspect(lines, pid, rejected=False, unresolved=None):
    states = []
    signals = events = unrelated = unassigned = 0
    for line in lines:
        entry = re.match(r'^[VDIWEF]/(Consent|FA-SVC|FA)\s*\(\s*(\d+)\):\s*(.*)', line)
        if not entry:
            continue
        tag, source, msg = entry.groups()
        if source != pid and tag != 'FA-SVC':
            continue
        if tag == 'Consent':
            states.extend(STATE.findall(msg))
        else:
            if tag == 'FA':
                signals += 1
            if EVENT.search(msg) and 'measurement is disabled' not in msg.lower():
                print('Event match', re.sub(r'[0-9a-fA-F]*\d[0-9a-fA-F]*', '#', msg)[:120], '|',
                      'process' if source == pid else 'service',
                      'package-listed' if PKG in msg else 'no-target-label',
                      'upload' if 'upload' in msg.lower() else 'event')
                # FA-SVC also records unrelated emulator packages. Only exclude an
                # explicitly identified other package. Anonymous service rows stay inconclusive.
                if tag == 'FA-SVC' and source != pid and PKG not in msg:
                    if re.search(r'(?:app(?:_id)?[, :]+|package[=: ]+|: )(?:com|org|android)\.[a-zA-Z0-9_.]+', msg, re.I):
                        unrelated += 1
                    else:
                        unassigned += 1
                else:
                    events += 1
    print('SDK counts', 'rejected' if rejected else 'pre-answer',
          'FA-lines', signals, 'attributed-events', events, 'other-service', unrelated,
          'unknown-service', unassigned, 'consent', states)
    if unassigned:
        require(unresolved is not None, 'Unattributed FA-SVC events; cannot certify absence')
        unresolved.append('rejected' if rejected else 'pre/transition')
        print('INCOMPLETE: anonymous service signal. Continue evidence collection only.')
    require(events == 0, f'Found {events} event or upload log lines. Inspect the isolated AVD.')
    require('on' not in states, 'Analytics enabled without consent')
    if rejected:
        require(states and states[-1] == 'off', 'No fresh off decision after rejection')
    else:
        require(signals and states, 'Inconclusive: FA or Consent logs missing')
    return states


def run(device, reject=None, measure=None):
    props = ['log.tag.FA', 'log.tag.FA-SVC']
    original = {p: device.shell('getprop', p) for p in props}

    def mark():
        token = 'dndX4' + str(time.monotonic_ns())
        device.shell('log', '-t', 'DndQa', token)
        return token

    def read(token, baseline=False):
        if not baseline:
            require(device.shell('pidof', PKG) == pid, 'App process changed')
        log = device.adb('logcat', '-d', '-v', 'brief', '-s', 'DndQa:I', 'Consent:D',
                         'FA:V', 'FA-SVC:V').decode(errors='replace')
        require(token in log, 'Observation start lost from log buffer')
        return log.split(token, 1)[1].splitlines()

    try:
        for p in props:
            device.shell('setprop', p, 'VERBOSE')
        # Descriptive control only. Never subtract anonymous service activity.
        require(not device.shell('pidof', PKG, check=False), 'Baseline requires stopped app')
        control = mark()
        time.sleep(20)
        lines = read(control, baseline=True)
        require(not device.shell('pidof', PKG, check=False), 'App launched during baseline')
        print('Baseline 20s FA-SVC event-like rows',
              sum('FA-SVC' in line and bool(EVENT.search(line)) for line in lines))
        start = mark()
        pid = device.launch('--ez', 'consent_eea', 'true')
        require(pid.isdigit(), 'One app PID required')
        print('Isolated app PID', pid)
        time.sleep(15)
        shown = 'auto' if reject else input('Leave unanswered. Is the EEA form visible? [yes/no] ').strip()
        require(shown in ('yes', 'no', 'auto'), 'Need an explicit observation')
        split = mark()
        unresolved = []
        inspect(read(start), pid, unresolved=unresolved)
        if not unresolved:
            print('Before response: 0 event/upload lines with FA and Consent signals.')
        if shown == 'no':
            print('INCOMPLETE: test ID did not show a form. Repeat rejection on an internal installation.')
            return 2
        if measure:
            none_measured(measure(), 'before the answer')
        if reject:
            if not reject():
                return 2
        else:
            require(input('Reject all purposes, return to the game, swipe, then type rejected: ').strip()
                == 'rejected', 'Rejection not confirmed')
        time.sleep(20)
        inspect(read(start), pid, unresolved=unresolved)  # include the entire transition, even the gap between markers
        inspect(read(split), pid, rejected=True, unresolved=unresolved)
        if measure:
            none_measured(measure(), 'after the rejection')
            # The same reading must find events once they are allowed, or a zero means nothing.
            device.stop()
            device.shell('pm', 'clear', PKG)
            device.launch()
            seen = {}
            for _ in range(12):
                time.sleep(5)
                seen = measure()
                if seen and (seen['service.events'] or seen['app.events']):
                    break
            else:
                print('INCOMPLETE: no events measured with analytics on, so the zero counts prove nothing.')
                return 2
            print('After rejection: analytics=off, 0 events measured before and after the answer; '
                  'control with analytics on was measured.')
            return 0
        if unresolved:
            print('INCOMPLETE: cannot certify absence for', sorted(set(unresolved)))
            return 2
        print('After rejection: analytics=off and 0 event/upload lines.')
        return 0
    finally:
        for key, value in original.items():
            device.shell('setprop', key, value or "''")


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fresh-avd', required=True)
    raise SystemExit(run(Device(parser.parse_args().fresh_avd)))
