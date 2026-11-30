import io
import json
import unittest
from unittest.mock import patch

import remote_tuning as tuning


class Response(io.BytesIO):
    def __init__(self, payload, etag):
        super().__init__(json.dumps(payload).encode())
        self.headers = {"ETag": etag}


class TuningTest(unittest.TestCase):
    def test_validate_rejects_overlap_unapproved_campaigns_and_out_of_range_values(self):
        approved = {"id": "chain_week", "startAt": 100, "endAt": 200}
        self.assertEqual('{"offlineMinimumMinutes":15}', tuning.valid_tuning('{"offlineMinimumMinutes":15}'))
        self.assertEqual({"schedule": [approved]}, json.loads(tuning.valid_tuning(json.dumps({"schedule": [approved]}))))
        for payload in (
            {"schedule": [approved, approved]},
            {"event": {**approved, "id": "clean_relay"}},
            {"openingUpgradeScalePermille": 991},
            {"eventBonusScalePermille": True},
            {"offlineMinimumMinutes": 4},
            {"event": {**approved, "endAt": tuning.DAY * 8}},
        ):
            with self.subTest(payload=payload), self.assertRaises(ValueError):
                tuning.valid_tuning(json.dumps(payload))

    @patch("remote_tuning.subprocess.check_output", return_value="test-token")
    @patch("remote_tuning.urlopen")
    def test_restore_copies_only_tuning_and_validates_before_publish(self, request, _token):
        current = {"version": {"versionNumber": "7"}, "parameters": {
            "tuning_json": {"valueType": "JSON", "defaultValue": {"value": "{\"veteranOfflinePercentDelta\":1}"}},
            "independent": {"valueType": "STRING", "defaultValue": {"value": "keep"}},
        }}
        prior = {"parameters": {"tuning_json": {"valueType": "JSON", "defaultValue": {"value": "{}"}}}}
        request.side_effect = [
            Response(current, "current"), Response(prior, "prior"),
            Response({}, "validation"), Response({"version": {"versionNumber": "8"}}, "new"),
        ]
        self.assertEqual(("7", "8"), tuning.publish("sample-project", "", 6))
        get, fetch, validate, publish = [call.args[0] for call in request.call_args_list]
        self.assertEqual("GET", get.get_method())
        self.assertTrue(fetch.full_url.endswith("?version_number=6"))
        self.assertTrue(validate.full_url.endswith("?validate_only=true"))
        self.assertEqual("current", validate.get_header("If-match"))
        self.assertEqual("current", publish.get_header("If-match"))
        body = json.loads(publish.data)["parameters"]
        self.assertEqual("{}", body["tuning_json"]["defaultValue"]["value"])
        self.assertEqual(current["parameters"]["independent"], body["independent"])


if __name__ == "__main__":
    unittest.main()
