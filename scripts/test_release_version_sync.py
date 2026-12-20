#!/usr/bin/env python3
"""Tests for the single-source VibeMusic release version."""

from __future__ import annotations

import tempfile
import unittest
from pathlib import Path

from sync_release_version import parse_version, sync_versions


class ReleaseVersionSyncTests(unittest.TestCase):
    def test_semver_maps_to_monotonic_android_and_ios_build_number(self):
        self.assertEqual(parse_version("1.2.2"), ("1.2.2", 1_002_002))
        self.assertEqual(parse_version("2.0.0"), ("2.0.0", 2_000_000))

    def test_rejects_non_stable_or_ambiguous_versions(self):
        for value in ("", "1.2", "1.2.3-beta", "01.2.3", "1.1000.0", "2100.0.0"):
            with self.subTest(value=value):
                with self.assertRaises(ValueError):
                    parse_version(value)

    def test_synchronizes_all_platforms_and_is_idempotent(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "app").mkdir()
            (root / "desktop").mkdir()
            (root / "ios").mkdir()
            (root / "ios/VibeMusic").mkdir()
            (root / "web-pwa/js").mkdir(parents=True)

            (root / "release-version.txt").write_text("1.2.2\n", encoding="utf-8")
            (root / "app/build.gradle.kts").write_text(
                '        versionCode = 4\n        versionName = "1.2.1"\n',
                encoding="utf-8",
            )
            (root / "desktop/build.gradle.kts").write_text(
                'version = "1.2.1"\nval appVersion = "1.2.1"\n',
                encoding="utf-8",
            )
            (root / "ios/project.yml").write_text(
                '    MARKETING_VERSION: "1.2.1"\n'
                '    CURRENT_PROJECT_VERSION: "4"\n',
                encoding="utf-8",
            )
            (root / "ios/VibeMusic/AppConfig.swift").write_text(
                'enum AppConfig {\n    static let appVersion = "1.2.1"\n}\n',
                encoding="utf-8",
            )
            (root / "web-pwa/js/util.js").write_text(
                "  VM.APP_VERSION = '1.2.1';\n",
                encoding="utf-8",
            )

            expected = ("1.2.2", 1_002_002)
            self.assertEqual(sync_versions(root), expected)
            self.assertEqual(sync_versions(root), expected)

            self.assertIn("versionCode = 1002002", (root / "app/build.gradle.kts").read_text())
            self.assertIn('versionName = "1.2.2"', (root / "app/build.gradle.kts").read_text())
            self.assertIn('version = "1.2.2"', (root / "desktop/build.gradle.kts").read_text())
            self.assertIn('val appVersion = "1.2.2"', (root / "desktop/build.gradle.kts").read_text())
            self.assertIn('MARKETING_VERSION: "1.2.2"', (root / "ios/project.yml").read_text())
            self.assertIn('CURRENT_PROJECT_VERSION: "1002002"', (root / "ios/project.yml").read_text())
            self.assertIn('static let appVersion = "1.2.2"', (root / "ios/VibeMusic/AppConfig.swift").read_text())
            self.assertIn("VM.APP_VERSION = '1.2.2';", (root / "web-pwa/js/util.js").read_text())


if __name__ == "__main__":
    unittest.main()
