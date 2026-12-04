import json
import unittest

from remote_tuning import prepare_tuning, valid_tuning


class RemoteTuningTest(unittest.TestCase):
    def test_fails_before_publishing_an_out_of_range_generation(self):
        for value in (
            '{"version":2,"generation":4,"values":{"offlineMinimumMinutes":4}}',
            '{"version":2,"generation":4,"values":{"eventBonusScalePermille":"990"}}',
            '{"version":2,"generation":-1,"values":{}}',
            '{"version":2,"generation":4,"values":{"passPrice":1000}}',
            '{"version":2,"generation":4,"rollback":true}',
        ):
            with self.assertRaises(ValueError):
                valid_tuning(value)

    def test_historical_rollback_republishes_a_monotone_complete_snapshot(self):
        current = '{"version":2,"generation":8,"values":{"offlineMinimumMinutes":10}}'
        older = '{"offlineMinimumMinutes":6}'
        self.assertEqual({"version": 2, "generation": 9, "values": {"offlineMinimumMinutes": 6}},
                         json.loads(prepare_tuning(older, current, restoring=True)))
        with self.assertRaises(ValueError):
            prepare_tuning(older, current)
        with self.assertRaises(ValueError):
            prepare_tuning(current, current)

    def test_overlapping_or_unapproved_campaigns_are_rejected(self):
        for windows in (
            [{"id": "asia_week", "startAt": 0, "endAt": 2}],
            [{"id": "chain_week", "startAt": 0, "endAt": 2},
             {"id": "chain_week", "startAt": 1, "endAt": 3}],
        ):
            with self.assertRaises(ValueError):
                valid_tuning(json.dumps({"version": 2, "generation": 9, "values": {"schedule": windows}}))
