"""X3. After Claude's SaveRecovery change, on a fresh disposable debug AVD only.
python3 scripts/android-recovery.py --fresh-avd emulator-5554
The operator confirms visible prompts and changes the AVD clock via Settings.
Use an isolated test account without cloud data. Discard the AVD after use.
"""
import argparse
import json
import re
import time
from dnd_emulator import Device, PKG, require

SAVE = 'files/save.json'
PREV = SAVE + '.previous'


def confirm(prompt):
    require(input(prompt + ' [yes] ').strip() == 'yes', 'Operator did not confirm')


def compare(before, after, seconds, clock=False):
    for key, default in [('wallet', '0'), ('level', 1)]:
        require(before.get(key, default) == after.get(key, default), key + ' changed')
    # At most one charge already close to maturity, then one per 30 s (Engine.chargeMs).
    delta = after['energy'] - before['energy']
    require(0 <= delta <= 1 + int(seconds / 30), 'Unexpected charge')
    if clock:
        def rewards(s):
            a = s.get('backup', {}).get('cloud', {}).get('account', {})
            return [a.get(k) for k in ('credits', 'streak', 'attendDay', 'missionDay',
                                       'missionProgressDay', 'missionProgress', 'tickets', 'starVouchers')]
        require(rewards(before) == rewards(after), 'Account rewards or mission day changed')


class Recovery(Device):
    def read(self, path=SAVE):
        return self.adb('exec-out', 'run-as', PKG, 'cat', path)

    def state(self, path=SAVE):
        return json.loads(self.read(path))['state']

    def start(self, expected, level=None):
        pid = self.launch()
        log = self.adb('logcat', '-d', '--pid=' + pid, '-s', 'SaveRecovery:I').decode()
        events = re.findall(r'source=(\w+) level=(\d+)', log)
        require(events and events[-1][0] == expected, 'Missing or wrong SaveRecovery source: ' + expected)
        if level is not None:
            require(int(events[-1][1]) == level, 'Wrong recovered level')
        return pid

    def swipe(self):
        before = self.state().get('swipes', 0)
        w, h = map(int, re.findall(r'(\d+)x(\d+)', self.shell('wm', 'size'))[-1])
        scale = w / 390
        y = int((350 + max(0, 390*h/w - 740)*.35) * scale)
        self.shell('input', 'swipe', str(int(300*scale)), str(y), str(int(60*scale)), str(y), '180')
        time.sleep(3)
        saved = self.state()
        require(saved.get('swipes', 0) > before, 'No committed swipe. Check overlay or energy.')
        return saved

    def after_previous(self, older):
        # A recovered session is in memory until the next game action saves it.
        confirm('Enter the board, check the recovery notice and make a normal save. Ready?')

    def corrupt(self, case):
        self.stop()
        older = self.state(PREV)
        if case == 'missing':
            self.shell('run-as', PKG, 'rm', SAVE)
        else:
            for path in ([SAVE, PREV] if case == 'both' else [SAVE]):
                raw = self.read(path)
                if path == SAVE:
                    damaged = raw[:len(raw)//2]
                self.adb('shell', '-T', 'run-as', PKG, 'tee', path, data=raw[:len(raw)//2])
                require(self.read(path) == raw[:len(raw)//2], 'Truncation failed')
        if case == 'both':
            # SaveRecovery reports the decoded state before creating the fallback session.
            self.start('UNREADABLE', 0)
            require(self.read(SAVE + '.unreadable') == damaged, 'Wrong quarantined bytes')
            confirm('New game at level 1 visible without crash or automatic cloud replacement?')
        else:
            self.start('PREVIOUS', older.get('level', 1))
            self.after_previous(older)
            require(self.state().get('level', 1) == older.get('level', 1), 'Wrong restored save')
            self.stop()
            self.start('PRIMARY', older.get('level', 1))
        print(case, 'verified')

    def clock(self, pid):
        confirm('Claim available attendance and missions, note balances, then disconnect the AVD from the network. Ready?')
        base = self.state()
        origin = int(self.shell('date', '+%s'))
        began = time.monotonic()
        for days in (1, 2, 0):
            confirm(f'Keep process alive. Set AVD date to original +{days} days. ' +
                    ('Reconnect now. ' if not days else 'Remain offline. ') +
                    'Return to game, try claiming again. No extra attendance, missions or offline reward, UI responsive?')
            elapsed = time.monotonic() - began
            offset = int(self.shell('date', '+%s')) - origin - elapsed
            require(abs(offset - days*86400) < 120, 'AVD clock offset not observed')
            require(self.shell('pidof', PKG) == pid, 'Process restarted during clock test')
            compare(base, self.state(), elapsed, clock=True)
            print('clock', days, 'verified')

    def run(self):
        self.start('MISSING')
        confirm('Finish onboarding on the disposable AVD, leave enough energy for ten swipes. Board ready?')
        for i in range(10):
            saved = self.swipe()
            began = time.monotonic()
            self.stop()
            pid = self.start('PRIMARY', saved.get('level', 1))
            compare(saved, self.state(), time.monotonic() - began)
            print('restart', i+1, 'verified')
        self.clock(pid)
        for case in ('cut', 'missing', 'both'):
            self.corrupt(case)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fresh-avd', required=True)
    Recovery(parser.parse_args().fresh_avd).run()
