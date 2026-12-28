"""Local synthetic observations only. Does not open any device or database file."""
import ast
import json
from pathlib import Path
import runpy
import sqlite3
import subprocess
import unittest

root = Path(__file__).parent
probe = runpy.run_path(str(root / 'android-consent.py'))


def measurement_counts(db):
    # Inspect first. Unknown layouts must never become zero-event evidence.
    counts = {}
    for table in ('events', 'raw_events', 'queue'):
        columns = {r[1] for r in db.execute('PRAGMA table_info(' + table + ')')}
        print('schema', table, sorted(columns))
        if 'app_id' not in columns:
            counts[table] = None
            continue
        counts[table] = db.execute('SELECT count(*) FROM ' + table + ' WHERE app_id=?',
                                   (probe['PKG'],)).fetchone()[0]
    return counts


class Evidence(unittest.TestCase):
    def test_schema_first(self):
        db = sqlite3.connect(':memory:')
        try:
            db.executescript('CREATE TABLE events(app_id TEXT); CREATE TABLE queue(payload BLOB);'
                             'INSERT INTO events VALUES ("other.app");')
            self.assertEqual(measurement_counts(db), dict(events=0, raw_events=None, queue=None))
            db.execute('INSERT INTO events VALUES (?)', (probe['PKG'],))
            self.assertEqual(measurement_counts(db)['events'], 1)
        finally:
            db.close()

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
