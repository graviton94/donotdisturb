"""Local synthetic observations only. Does not open any device or database file."""
import ast
import json
from pathlib import Path
import runpy
import sqlite3
import subprocess
import tempfile
import unittest

root = Path(__file__).parent
probe = runpy.run_path(str(root / 'android-consent.py'))


class Evidence(unittest.TestCase):
    def test_measured_counts(self):
        """Real files through the same copy: only our app counts, an unknown layout is never zero."""
        with tempfile.TemporaryDirectory() as folder:
            service, local = Path(folder) / 'service.db', Path(folder) / 'local.db'

            def make(path, script):
                path.unlink(missing_ok=True)
                db = sqlite3.connect(path)
                db.executescript(script)
                db.commit()
                db.close()

            files = {probe['GMS_DB']: service, probe['APP_DBS'] + 'google_app_measurement_local.db': local}

            class Phone:
                def shell(self, _, remote, check=True):
                    return remote if files.get(remote) and files[remote].exists() else 'No such file'

                def adb(self, _, __, remote):
                    return files[remote].read_bytes()

            tables = ('CREATE TABLE events(app_id TEXT, name TEXT); CREATE TABLE raw_events(app_id TEXT);'
                      'CREATE TABLE queue(app_id TEXT); INSERT INTO events VALUES ("other.app", "x");')
            make(service, tables)
            make(local, 'CREATE TABLE messages(type INTEGER, entry BLOB); INSERT INTO messages VALUES (1, "");')
            clean = probe['measured'](Phone())
            self.assertEqual(set(clean.values()), {0})
            probe['none_measured'](clean, 'test')
            make(service, tables + 'INSERT INTO events VALUES ("%s", "first_open");' % probe['PKG'])
            ours = probe['measured'](Phone())
            self.assertEqual(ours['service.events'], 1)
            make(local, 'CREATE TABLE messages(type INTEGER, entry BLOB); INSERT INTO messages VALUES (0, "");')
            self.assertEqual(probe['measured'](Phone())['app.messages'], 1)
            waiting = probe['measured'](Phone())
            make(local, 'CREATE TABLE messages(type INTEGER, entry BLOB);')
            make(service, 'CREATE TABLE events(payload BLOB); CREATE TABLE raw_events(app_id TEXT);'
                          'CREATE TABLE queue(app_id TEXT);')
            unknown = probe['measured'](Phone())
            self.assertIsNone(unknown['service.events'])
            for counts in (ours, waiting, unknown, {}):
                with self.assertRaises(RuntimeError):
                    probe['none_measured'](counts, 'test')

    def test_only_the_form_on_screen_is_tapped(self):
        def tab(name, **place):
            return dict(id=name, description=json.dumps(dict(dict(
                attached=True, visible=True, empty=False, width=1080, height=2100, screenX=0, screenY=80), **place)))
        tabs = [tab('kept', attached=False, empty=True, width=0), tab('form'), dict(id='old')]
        shown = probe['on_screen'](tabs)
        self.assertEqual([t['id'] for t, _ in shown], ['form'])
        self.assertEqual(probe['tap_point'](shown[0][1], dict(x=196, y=700, dpr=2.75)), (539, 2005))
        self.assertIsNone(probe['tap_point'](shown[0][1], dict(x=196, y=900, dpr=2.75)))

    def test_service_ambiguity_survives_off(self):
        inspect = probe['inspect']
        pending = []
        service = 'V/FA-SVC (77): Logging event: anonymous'
        lines = ['D/Consent (42): analytics=waiting', 'V/FA (42): measurement is disabled', service]
        inspect(lines, '42', unresolved=pending)
        inspect(['D/Consent (42): analytics=off'], '42', rejected=True, unresolved=pending)
        self.assertTrue(pending)
        with self.assertRaises(RuntimeError):
            inspect(lines + ['V/FA (42): Logging event: synthetic'], '42', unresolved=pending)

    def test_recovery_export(self):
        source = ast.parse((root / 'approved-avd.py').read_text())
        js, = [n.value for n in ast.walk(source) if isinstance(n, ast.Constant)
               and 'const qa = window.__mrest' in str(n.value)]
        for card, hidden, qa, expected in (
            (False, True, {'started': True}, True), (False, True, {'vn': True}, True),
            (True, True, {'started': True}, False), (False, False, {'started': True}, False),
            (False, True, {}, False), (False, True, None, False)):
            code = ('const [card,hidden,qa]=' + json.dumps([card, hidden, qa]) +
                    ';global.window=qa?{__mrest:()=>qa}:{};global.document={querySelector:' +
                    's=>s==="#boot"?{hidden}:card};console.log(' + js + ')')
            flags = json.loads(subprocess.check_output(['node', '-e', code]))
            self.assertEqual(flags['closed'] and flags['bootHidden'] and
                             (flags['started'] or flags['guide']), expected)


if __name__ == '__main__':
    unittest.main()
