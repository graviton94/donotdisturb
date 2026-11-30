"""Install the already built app and reuse its trade-smoke save for the input A/B."""
import json
import pathlib
import runpy
import subprocess
import sys
import traceback
import urllib.request

def main():
    smoke = runpy.run_path('scripts/android-smoke.py')
    adb = smoke['adb']
    package = smoke['PACKAGE']
    fixture = json.loads(next(pathlib.Path('probe/save').rglob('00-attendance.json')).read_text())
    fixture['state']['wallet'] = '1000000000000000'
    adb('shell', 'svc', 'power', 'stayon', 'true', timeout=10)
    adb('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP', timeout=10)
    adb('shell', 'wm', 'dismiss-keyguard', timeout=10, check=False)
    adb('shell', 'cmd', 'uimode', 'night', sys.argv[1], timeout=10)
    mode = adb('shell', 'cmd', 'uimode', 'night', capture_output=True, text=True, timeout=10).stdout.strip()
    assert mode.endswith(sys.argv[1]), mode
    print('::notice title=Device mode::' + mode, flush=True)
    adb('install', '-r', 'probe/apk/app-debug.apk', timeout=90)
    adb('shell', 'run-as', package, 'mkdir', '-p', 'files', timeout=10)
    adb('shell', '-T', 'run-as', package, 'tee', 'files/save.json', input=json.dumps(fixture), text=True,
        stdout=subprocess.DEVNULL, timeout=10)
    try:
        smoke['foreground_launch']('--ez', 'balance_smoke', 'true', restart=True)
    except AssertionError:
        adb('shell', 'input', 'keyevent', 'KEYCODE_BACK', timeout=10)
        smoke['foreground_launch']('--ez', 'balance_smoke', 'true', restart=True)
    pid = smoke['wait_for'](smoke['game_pid'], 'The game did not start')[0]
    port = adb('forward', 'tcp:0', f'localabstract:webview_devtools_remote_{pid}',
               capture_output=True, text=True, timeout=10).stdout.strip()
    endpoint = f'http://127.0.0.1:{port}'

    def ready():
        try:
            with urllib.request.urlopen(endpoint + '/json/list', timeout=3) as res:
                return any('/assets/game/index.html' in tab.get('url', '') for tab in json.load(res))
        except OSError:
            return False

    smoke['wait_for'](ready, 'No debug WebView page')
    result = subprocess.run(['node', 'scripts/android-touch-probe.cjs', endpoint, sys.argv[1], sys.argv[2]], capture_output=True, text=True, timeout=125)
    print(result.stdout, end='')
    if result.returncode:
        raise RuntimeError(' | '.join(result.stderr.splitlines()[:12]) or f'Node exited with {result.returncode}')

try:
    main()
except Exception as error:
    if isinstance(error, subprocess.TimeoutExpired) and error.stdout:
        out = error.stdout.decode(errors='replace') if isinstance(error.stdout, bytes) else error.stdout
        print('::notice title=Partial cross-theme results::' + ' | '.join(out.splitlines()[-8:])[-1700:], flush=True)
    detail = ' | '.join(traceback.format_exc().splitlines()[-11:])
    print('::error title=Touch comparison::'+detail[-1900:], flush=True)
    raise SystemExit(1)
