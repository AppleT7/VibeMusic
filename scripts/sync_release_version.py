#!/usr/bin/env python3
"""Synchronize VibeMusic platform version metadata from release-version.txt."""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path


VERSION_RE = re.compile(r"^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$")


def parse_version(raw: str) -> tuple[str, int]:
    version = raw.strip().removeprefix("v")
    match = VERSION_RE.fullmatch(version)
    if not match:
        raise ValueError(
            "release-version.txt must contain a stable semantic version "
            "in MAJOR.MINOR.PATCH format, for example 1.2.3"
        )

    major, minor, patch = (int(value) for value in match.groups())
    if major > 2099 or minor > 999 or patch > 999:
        raise ValueError(
            "Version components exceed the supported Android versionCode range "
            "(major <= 2099, minor <= 999, patch <= 999)"
        )

    # Monotonically increasing for supported stable semantic versions.
    android_version_code = major * 1_000_000 + minor * 1_000 + patch
    if android_version_code <= 0 or android_version_code > 2_100_000_000:
        raise ValueError("Calculated Android versionCode is outside Google's supported range")

    return version, android_version_code


def replace_once(path: Path, pattern: str, replacement: str, label: str) -> None:
    if not path.is_file():
        raise FileNotFoundError(f"Required version file is missing: {path}")

    source = path.read_text(encoding="utf-8")
    updated, count = re.subn(pattern, replacement, source, flags=re.MULTILINE)
    if count != 1:
        raise ValueError(
            f"Expected exactly one {label} in {path}, found {count}. "
            "Refusing to guess which value should change."
        )
    path.write_text(updated, encoding="utf-8")


def sync_versions(root: Path) -> tuple[str, int]:
    release_file = root / "release-version.txt"
    if not release_file.is_file():
        raise FileNotFoundError(f"Required release version file is missing: {release_file}")

    version, version_code = parse_version(release_file.read_text(encoding="utf-8"))

    replace_once(
        root / "app/build.gradle.kts",
        r'^(\s*versionCode\s*=\s*)\d+\s*$',
        rf"\g<1>{version_code}",
        "Android versionCode",
    )
    replace_once(
        root / "app/build.gradle.kts",
        r'^(\s*versionName\s*=\s*)"[^"]+"\s*$',
        rf'\g<1>"{version}"',
        "Android versionName",
    )
    replace_once(
        root / "desktop/build.gradle.kts",
        r'^version\s*=\s*"[^"]+"\s*$',
        f'version = "{version}"',
        "Desktop project version",
    )
    replace_once(
        root / "desktop/build.gradle.kts",
        r'^val appVersion\s*=\s*"[^"]+"\s*$',
        f'val appVersion = "{version}"',
        "Desktop packaged app version",
    )
    replace_once(
        root / "ios/project.yml",
        r'^(\s*MARKETING_VERSION:\s*)"[^"]+"\s*$',
        rf'\g<1>"{version}"',
        "iOS marketing version",
    )
    replace_once(
        root / "ios/project.yml",
        r'^(\s*CURRENT_PROJECT_VERSION:\s*)"[^"]+"\s*$',
        rf'\g<1>"{version_code}"',
        "iOS build number",
    )
    replace_once(
        root / "ios/VibeMusic/AppConfig.swift",
        r'^( *static let appVersion *= *)"[^"]+" *$',
        rf'\g<1>"{version}"',
        "iOS runtime app version",
    )
    replace_once(
        root / "web-pwa/js/util.js",
        r"^(\s*VM\.APP_VERSION\s*=\s*)'[^']+';\s*$",
        rf"\g<1>'{version}';",
        "PWA app version",
    )

    return version, version_code


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--root",
        type=Path,
        default=Path(__file__).resolve().parents[1],
        help="Repository root (defaults to the parent of this script)",
    )
    args = parser.parse_args()

    try:
        version, version_code = sync_versions(args.root.resolve())
    except (OSError, ValueError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 1

    print(
        f"VibeMusic platform versions synchronized: {version} "
        f"(Android versionCode / iOS build number: {version_code})"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
,
        rf'\g<1>"{version}"',
        "iOS runtime app version",
    )
    replace_once(
        root / "web-pwa/js/util.js",
        r"^(\s*VM\.APP_VERSION\s*=\s*)'[^']+';\s*$",
        rf"\g<1>'{version}';",
        "PWA app version",
    )

    return version, version_code


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--root",
        type=Path,
        default=Path(__file__).resolve().parents[1],
        help="Repository root (defaults to the parent of this script)",
    )
    args = parser.parse_args()

    try:
        version, version_code = sync_versions(args.root.resolve())
    except (OSError, ValueError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 1

    print(
        f"VibeMusic platform versions synchronized: {version} "
        f"(Android versionCode / iOS build number: {version_code})"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
