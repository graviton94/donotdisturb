"""Run only on a freshly created GitHub-hosted AVD, never on a paired device."""
import datetime
import json
import os
import re
import runpy
import subprocess
import sys
import time
import urllib.request
from pathlib import Path
import xml.etree.ElementTree as ET
from dnd_emulator import Device, PKG, require

root = Path(__file__).resolve().parent
qa = runpy.run_path(str(root / 'android-recovery.py'))
consent = runpy.run_path(str(root / 'android-consent.py'))


class Probe(qa['Recovery']):
    def game(self, method, **args):
        return self.evaluate('Game.call(' + json.dumps(method) + ',' + json.dumps(json.dumps(args)) + ')')

    def evaluate(self, js):
        import websocket
        pid = self.shell('pidof', PKG)
        self.adb('forward', 'tcp:9222', 'localabstract:webview_devtools_remote_' + pid)
        with urllib.request.urlopen('http://127.0.0.1:9222/json', timeout=8) as r:
            page = next(x for x in json.load(r) if 'appassets.androidplatform.net' in x['url'])
        ws = websocket.create_connection(page['webSocketDebuggerUrl'], timeout=10, suppress_origin=True)
        try:
            ws.send(json.dumps(dict(id=1, method='Runtime.evaluate', params=dict(expression=js, returnByValue=True))))
            while True:
                reply = json.loads(ws.recv())
                if reply.get('id') == 1:
                    return json.loads(reply['result']['result']['value'])
        finally:
            ws.close()

    def after_previous(self, older):
        state = self.game('snapshot')
        require(state['level'] == older.get('level', 1), 'Incorrect in-memory recovery')
        self.notice()
        self.game('attend')  # regular game call queues a save even for already-claimed attendance
        time.sleep(2)

    def notice(self):
        deadline = time.monotonic()+45
        while time.monotonic() < deadline:
            if self.evaluate("JSON.stringify(!!document.querySelector('#boot-go')?.getClientRects().length)"):
                self.evaluate("document.querySelector('#boot-go').click(); JSON.stringify(true)")
                break
            time.sleep(0.5)
        ready = """JSON.stringify((() => {
            const card = document.querySelector('#cf.one.on');
            if (!card) return false;
            return ['#cf-t','#cf-w','#cf-ok'].every(selector => {
                const el = card.querySelector(selector);
                if (!el || !el.textContent.trim()) return false;
                const box = el.getBoundingClientRect();
                const top = document.elementFromPoint(box.x + box.width / 2, box.y + box.height / 2);
                return box.width > 0 && box.height > 0 && box.top >= 0 && box.bottom <= innerHeight + 1 &&
                       box.left >= -1 && box.right <= innerWidth + 1 &&
                       el.scrollHeight <= el.clientHeight + 2 && el.scrollWidth <= el.clientWidth + 2 &&
                       (el.contains(top) || card.contains(top));
            });
        })())"""
        for _ in range(40):
            if self.evaluate(ready):
                break
            time.sleep(.5)
        time.sleep(.6)
        self.capture()
        require(self.evaluate(ready), 'Recovery card missing, obscured or clipped')
        self.evaluate("document.querySelector('#cf-ok').click(); JSON.stringify(true)")
        # started is scoped to the game script. Use its exported QA accessor.
        for _ in range(30):
            flags = self.evaluate("""JSON.stringify((() => {
                const qa = window.__mrest?.();
                return {closed: !document.querySelector('#cf.on'),
                        bootHidden: !!document.querySelector('#boot')?.hidden,
                        started: !!qa?.started, guide: !!qa?.vn,
                        hook: !!qa};
            })())""")
            if flags['closed'] and flags['bootHidden'] and (flags['started'] or flags['guide']):
                print('Recovery card read and dismissed; board or guide started')
                return
            time.sleep(.5)
        raise RuntimeError('Post-confirm ' + str(flags))

    def restarts(self):
        for i in range(10):
            s = self.game('snapshot')
            self.game('swipe', id=str(s['rows'][2]['id']))
            time.sleep(3)
            before = self.state()
            require(before.get('swipes', 0) == s['swipes'] + 1, 'Swipe was not persisted')
            start = time.monotonic()
            self.stop()
            self.start('PRIMARY', before.get('level', 1))
            after = self.game('snapshot')
            qa['compare'](before, after, time.monotonic() - start)
            require(before['swipes'] == after['swipes'], 'Lost swipe')
            print('PRIMARY', i+1, 'level/wallet/charge checked')

    def dates(self):
        pid = self.shell('pidof', PKG)
        self.game('attend')
        self.game('claimMissions')
        time.sleep(2)
        state = self.state()
        start = time.monotonic()
        now = int(self.shell('date', '+%s'))
        self.shell('settings', 'put', 'global', 'auto_time', '0')
        try:
            self.shell('cmd', 'connectivity', 'airplane-mode', 'enable')
            self.shell('svc', 'wifi', 'disable')
            for days in (1, 2, 0):
                epoch = now + days * 86400 + int(time.monotonic()-start)
                stamp = datetime.datetime.fromtimestamp(epoch, datetime.timezone.utc).strftime('%m%d%H%M%Y.%S')
                self.shell('date', '-u', stamp)
                require(abs(int(self.shell('date', '+%s')) - epoch) < 5, 'AVD time not changed')
                if days == 0:
                    self.shell('cmd', 'connectivity', 'airplane-mode', 'disable')
                    self.shell('svc', 'wifi', 'enable')
                time.sleep(5)
                require(self.shell('pidof', PKG) == pid, 'Process died')
                self.game('attend')
                self.game('claimMissions')
                self.game('snapshot')
                time.sleep(2)
                qa['compare'](state, self.state(), time.monotonic()-start, clock=True)
                print('clock offset days', days, 'saved rewards checked')
        finally:
            self.shell('settings', 'put', 'global', 'auto_time', '1')
            self.shell('cmd', 'connectivity', 'airplane-mode', 'disable')
            self.shell('svc', 'wifi', 'enable')


def why_no_form(d):
    """The screenshots stay in the artifact, so the log itself has to say whether the form was up. Prints no page text."""
    with urllib.request.urlopen('http://127.0.0.1:9222/json', timeout=5) as r:
        for tab in json.load(r):
            try:
                place = json.loads(tab.get('description') or '{}')
            except ValueError:
                place = {}
            print('WebView', tab.get('type'), tab.get('url', '').split('?')[0][:60],
                  {k: place.get(k) for k in ('attached', 'visible', 'empty', 'width', 'height', 'screenX', 'screenY')})
    windows = d.shell('dumpsys', 'window', 'windows', check=False)
    print('App windows', len(re.findall(r'Window #\d+ Window\{[^}]*' + re.escape(PKG), windows)),
          re.findall(r'mCurrentFocus=.*', d.shell('dumpsys', 'window', check=False))[:1],
          re.findall(r'mWakefulness=\w+', d.shell('dumpsys', 'power', check=False))[:1])
    log = d.adb('logcat', '-d', '-v', 'time', '-s', 'Ads:V', 'UserMessagingPlatform:V', 'Consent:D').decode(errors='replace')
    # our own lines say whether the form gave up; the SDK's list of empty settings would push them out
    ours = [x for x in log.splitlines() if 'Stored info not exists' not in x and 'Receive consent action' not in x]
    for line in ours[-30:]:
        print('  ', re.sub(r'[0-9A-Fa-f]{12,}', '#', line)[:200])


def run():
    require(os.getenv('GITHUB_ACTIONS') == 'true' and os.getenv('RUNNER_ENVIRONMENT') == 'github-hosted',
            'GitHub-hosted runner only')
    serials = re.findall(r'^(emulator-\d+)\s+device$', subprocess.check_output(['adb','devices'], text=True), re.M)
    require(len(serials) == 1, 'One fresh AVD required')
    serial = serials[0]
    mode = sys.argv[1]
    if mode in ('X3', 'X4'):   # X4 reads the measurement service's own counters
        subprocess.run(['adb', '-s', serial, 'root'], check=True)
        subprocess.run(['adb', '-s', serial, 'wait-for-device'], check=True)
    require(subprocess.run(['adb','-s',serial,'shell','pm','path',PKG], capture_output=True).stdout.strip() == b'',
            'Unexpected existing installation')
    subprocess.run(['adb', '-s', serial, 'install', 'build/apk/app-debug.apk'], check=True)
    if mode == 'X4':
        d = Device(serial)
        def answer():
            import websocket
            Path('build/evidence').mkdir(parents=True, exist_ok=True)
            pid = d.shell('pidof', PKG)
            d.adb('forward', 'tcp:9222', 'localabstract:webview_devtools_remote_' + pid)
            # Only use on-screen controls exposed by the consent form. Do not
            # set TCF preferences or invoke a consent callback from the test.
            # The page only says where the button is; a real tap on the display presses it.
            js = """JSON.stringify((() => {
                const visible = x => x.getClientRects().length && !x.disabled &&
                    getComputedStyle(x).visibility === 'visible';
                const controls = [...document.querySelectorAll('button,[role=button],a')].filter(visible);
                for (const [action, choices] of [
                    ['reject',['reject all','decline all','do not consent','refuse all','모두 거부','동의하지 않음']],
                    ['manage',['manage options','manage choices','manage settings','옵션 관리']]]) {
                    const found = controls.filter(e=>choices.includes((e.innerText||'').trim().toLowerCase()));
                    if (found.length === 1) {
                        found[0].scrollIntoView({block: 'nearest'});
                        const b = found[0].getBoundingClientRect();
                        return {action, x: b.x + b.width / 2, y: b.y + b.height / 2, dpr: devicePixelRatio};
                    }
                }
                return {action: 'none'};
            })())"""

            def look():
                with urllib.request.urlopen('http://127.0.0.1:9222/json', timeout=5) as r:
                    tabs = [x for x in json.load(r) if x.get('type') == 'page' and
                            'appassets.androidplatform.net' not in x['url']]
                shown = consent['on_screen'](tabs)
                print('Consent WebViews', len(tabs), 'on screen', len(shown))
                for tab, place in shown:
                    ws = websocket.create_connection(tab['webSocketDebuggerUrl'],timeout=8,suppress_origin=True)
                    try:
                        ws.send(json.dumps(dict(id=2,method='Runtime.evaluate',params=dict(expression=js,returnByValue=True))))
                        while True:
                            reply=json.loads(ws.recv())
                            if reply.get('id') == 2:
                                spot=json.loads(reply['result']['result'].get('value','{"action":"none"}'))
                                break
                    finally:
                        ws.close()
                    if spot['action'] != 'none':
                        return spot['action'], consent['tap_point'](place, spot)
                return 'none', None

            began = time.monotonic()   # a slow emulator can take longer than the quiet period to put the form up
            while look()[0] == 'none' and time.monotonic() - began < 60:
                time.sleep(4)
            print('Form after', round(time.monotonic() - began), 's more')
            for attempt in (1, 2, 3):
                Path(f'build/evidence/eea-{attempt}.png').write_bytes(d.adb('exec-out', 'screencap', '-p'))
                action, point = look()
                print('EEA control:', action, 'at', point)
                if point:
                    d.shell('input', 'tap', str(point[0]), str(point[1]))
                    time.sleep(3)
                    Path(f'build/evidence/eea-{attempt}-tapped.png').write_bytes(d.adb('exec-out', 'screencap', '-p'))
                    if action == 'reject':
                        if look()[0] == 'none':
                            return True
                        print('The form is still open after the tap')
                    continue
                # Accessibility fallback. Some animated screens never become idle.
                path = f'/sdcard/consent-{attempt}.xml'
                d.shell('uiautomator', 'dump', '--compressed', path, check=False)
                xml = d.shell('cat', path, check=False)
                if not xml.strip().startswith('<'):
                    print('EEA accessibility tree unavailable; retry CDP')
                    time.sleep(1)
                    continue
                try:
                    tree = ET.fromstring(xml)
                except ET.ParseError:
                    print('EEA accessibility dump unavailable; rejection unverified')
                    return False
                matches = [x for x in tree.iter('node') if x.get('package') == PKG and
                           x.get('text', '').strip().lower() in ('reject all', 'decline all', 'do not consent', '모두 거부')]
                if len(matches) != 1:
                    print('EEA accessibility tree: reject buttons', len(matches))
                    time.sleep(1)
                    continue
                x, y, right, bottom = map(int, re.findall(r'\d+', matches[0].get('bounds')))
                d.shell('input', 'tap', str((x+right)//2), str((y+bottom)//2))
                return True
            why_no_form(d)
            return False
        code = consent['run'](d, reject=answer, measure=lambda: consent['measured'](d))
        if code:
            print('::warning::Rejection unverified. No unambiguous reject-all button.')
            raise SystemExit(code)
        return
    require(mode == 'X3', 'Unknown mode')
    d = Probe(serial)
    d.start('MISSING')
    time.sleep(5)
    errors = []
    def capture():
        Path('build/evidence').mkdir(parents=True, exist_ok=True)
        Path('build/evidence/' + case + '.png').write_bytes(d.adb('exec-out','screencap','-p'))
        print('::warning::Visual check pending for', case)
    # Save recovery, notice review and cloud checks are distinct. Never answer a visual question automatically.
    d.capture = capture
    qa['Recovery'].corrupt.__globals__['confirm'] = lambda prompt: d.notice()
    if os.getenv('RECOVERY_ONLY') == '1':
        d.game('attend')
        time.sleep(2)
        d.stop()
        d.start('PRIMARY')
        time.sleep(6)
        checks = []
    else:
        checks = [('restart', d.restarts), ('clock', d.dates)]
    for case, test in checks + [(v, None) for v in ('cut','missing','both')]:
        try:
            if test:
                test()
            else:
                d.corrupt(case)
                if case == 'both':
                    require(d.game('snapshot')['level'] == 1, 'Wrong fresh level')
        except Exception as exc:
            errors.append(case)
            print('::error::', case, type(exc).__name__, str(exc)[:100] if isinstance(exc, RuntimeError) else '')
    require(not errors, 'Checks failed: ' + ','.join(errors))


if __name__ == '__main__':
    run()
