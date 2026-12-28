"""X4. Fresh, disposable, Firebase-enabled debug AVD only.
python3 scripts/android-consent.py --fresh-avd emulator-5554
Leave the form unanswered until prompted. Exit 2 means incomplete, not passed.
This examines SDK logs, not packets. Do not use an AVD shared with other apps.
"""
import argparse
import re
import time
from dnd_emulator import Device, PKG, require

EVENT = re.compile(r'logging event|event logged|uploading (?:data|events?|bundle)|'
                   r'successful upload|uploading data|network upload|sending event|'
                   r'event recorded|saving event|logging .*event:', re.I)
STATE = re.compile(r'analytics=(on|off|waiting)\b')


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
                print('Event match', 'process' if source == pid else 'service',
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


def run(device, reject=None):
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
        if reject:
            if not reject():
                return 2
        else:
            require(input('Reject all purposes, return to the game, swipe, then type rejected: ').strip()
                == 'rejected', 'Rejection not confirmed')
        time.sleep(20)
        inspect(read(start), pid, unresolved=unresolved)  # include the entire transition, even the gap between markers
        inspect(read(split), pid, rejected=True, unresolved=unresolved)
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
