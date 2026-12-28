"""Offline fixtures only. Run with python3 scripts/test-dnd-emulator.py."""
from pathlib import Path
import runpy
import unittest

root = Path(__file__).resolve().parent
recovery = runpy.run_path(str(root / 'android-recovery.py'))
inspect = runpy.run_path(str(root / 'android-consent.py'))['inspect']


class Checks(unittest.TestCase):
    def test_recovery(self):
        before = {'energy': 5}
        compare = recovery['compare']
        compare(before, {'energy': 6}, 5)
        for after in [{'energy': 4}, {'energy': 7}, {**before, 'wallet': '12'}, {**before, 'level': 2},
                      {**before, 'backup': {'cloud': {'account': {'attendDay': 42}}}}]:
            with self.subTest(after=after), self.assertRaises(RuntimeError):
                compare(before, after, 5, True)
        with self.assertRaises(RuntimeError):
            recovery['Recovery']('physical')

    def test_consent(self):
        waiting = 'D/Consent (  42): status=2 analytics=waiting for the answer held=1'
        off = 'D/Consent (  42): status=3 analytics=off held=0'
        disabled = 'V/FA      (  42): App measurement is disabled'
        inspect([waiting, disabled], '42')
        inspect([off], '42', True)
        for extra in ['V/FA (42): Logging event (FE): launch',
                      'V/FA-SVC (77): Uploading data. app, uncompressed size',
                      'D/Consent (42): analytics=on']:
            with self.subTest(extra=extra), self.assertRaises(RuntimeError):
                inspect([waiting, disabled, extra], '42')
        for lines, rejected in [([], False), ([waiting], False), ([disabled], False),
                                ([waiting], True), ([off.replace('42', '99')], True)]:
            with self.subTest(lines=lines), self.assertRaises(RuntimeError):
                inspect(lines, '42', rejected)


if __name__ == '__main__':
    unittest.main()
