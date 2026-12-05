import unittest

from cloud_save import MAX_BYTES, revision, valid_write, write_choice


class CloudSaveTest(unittest.TestCase):
    def test_two_branches_never_overwrite_without_review(self):
        head = {"save": "A", "revision": "first"}
        self.assertEqual("retain_head", write_choice(head, "first", "B", True))
        head = {"save": "B", "revision": "second"}
        self.assertEqual("conflict", write_choice(head, "first", "C", True))
        self.assertEqual("unchanged", write_choice(head, "first", "B", True))
        self.assertEqual("retain_head", write_choice(head, "second", "C", True))

    def test_unreadable_head_keeps_previous_generation(self):
        head = {"save": "", "revision": "damaged"}
        self.assertEqual("keep_recovery", write_choice(head, "damaged", "recovered", False))
        self.assertNotEqual(revision({"save": "A"}), revision({"save": "B"}))
        self.assertIsNone(revision({}))

    def test_input_size_and_types(self):
        self.assertTrue(valid_write({"save": "{}", "expectedRevision": None}))
        self.assertFalse(valid_write({"save": "é" * (MAX_BYTES // 2), "expectedRevision": None}))
        self.assertFalse(valid_write({"save": "{}", "expectedRevision": False}))
        self.assertFalse(valid_write({"save": "{}", "expectedRevision": None, "owner": ""}))
