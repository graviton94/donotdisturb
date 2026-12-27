#!/usr/bin/env python3
"""Type-checks the Android files that talk to the core, without an Android SDK.

GameBridge, GameClock, MiruReminders, Billing, Account, Ads, Telemetry and fx are compiled against android-all (Maven Central), the core and stubs
written by hand (stub/): a wrong idea of a library in a stub is only found by an APK build, and so are the files not judged here.
Usage: python3 tools/android-check/run.py [gradle options]"""
import glob, os, re, subprocess, sys
HERE = os.path.dirname(os.path.abspath(__file__)); APP = os.path.join(HERE, '../../app/')
JUDGED = ('GameBridge.kt', 'GameClock.kt', 'MiruReminders.kt', 'fx/', 'platform/Billing.kt', 'platform/Account.kt', 'platform/Ads.kt', 'platform/Telemetry.kt')

ids, n = {}, 1
for f in glob.glob(APP + 'src/main/res/*/*'):
    kind = os.path.basename(os.path.dirname(f)).split('-')[0]
    if kind == 'values':
        for t, name in re.findall(r'<(string|color|style|dimen|bool|integer)\s+name="([^"]+)"', open(f, encoding='utf-8').read()): ids.setdefault(t, set()).add(name.replace('.', '_'))
    else: ids.setdefault(kind, set()).add(os.path.basename(f).split('.')[0])
out = 'package com.graviton94.notificationcleaner\n\nobject R {\n'
for kind, names in ids.items():
    out += f'    object {kind} {{\n'
    for name in sorted(names): out += f'        const val {name} = {n}\n'; n += 1
    out += '    }\n'
fields = {}
for t, name in re.findall(r'buildConfigField\("(String|boolean)", "([A-Z_]+)"', open(APP + 'build.gradle.kts', encoding='utf-8').read()): fields[name] = t
fields.update(DEBUG='boolean', VERSION_NAME='String')
out += '}\nobject BuildConfig {\n' + ''.join(f'    const val {k} = {"true" if t == "boolean" else chr(34) * 2}\n' for k, t in fields.items()) + '}\n'
open(os.path.join(HERE, 'stub/R.kt'), 'w', encoding='utf-8').write(out)

log = subprocess.run(['gradle', '-q', 'compileKotlin', '-Pkotlin.incremental=false', '-Pkotlin.compiler.execution.strategy=in-process', '--no-daemon', *sys.argv[1:]],
                     cwd=HERE, stdin=subprocess.DEVNULL, capture_output=True, text=True); text = log.stdout + log.stderr
found = [l.split('notificationcleaner/', 1)[1] for l in text.splitlines() if l.startswith('e: ') and 'notificationcleaner/' in l]
if not found and log.returncode: sys.exit(text[-2000:])
bad = [l for l in found if l.startswith(JUDGED)]
print('\n'.join(bad) or f'ok: the files that call the core compile ({len(found)} lines elsewhere wait for the Android libraries)')
sys.exit(1 if bad else 0)
