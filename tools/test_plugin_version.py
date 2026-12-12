"""Unit tests for the release-version calculator."""
import unittest

import plugin_version


class NextVersionTest(unittest.TestCase):
    def test_patch_bumps_the_last_number(self):
        self.assertEqual(plugin_version.next_version('v1.2.3', 'patch'), '1.2.4')

    def test_minor_bumps_and_resets_the_patch(self):
        self.assertEqual(plugin_version.next_version('v1.2.3', 'minor'), '1.3.0')

    def test_major_bumps_and_resets_minor_and_patch(self):
        self.assertEqual(plugin_version.next_version('v1.2.3', 'major'), '2.0.0')

    def test_rejects_malformed_tags_and_unknown_bumps(self):
        with self.assertRaises(ValueError):
            plugin_version.next_version('1.2.3', 'patch')
        with self.assertRaises(SystemExit):
            plugin_version.main(['sideways'])


if __name__ == '__main__':
    unittest.main()
