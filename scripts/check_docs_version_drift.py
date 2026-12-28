#!/usr/bin/env python3
"""Ensure docs quoting the canonical release version match release-version.txt."""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
EXPECTED = (ROOT / "release-version.txt").read_text(encoding="utf-8").strip()

checks = [
    (
        ROOT / "AGENTS.md",
        re.compile(r"release-version\.txt`\s*\(currently\s*`([0-9]+\.[0-9]+\.[0-9]+)`\)"),
    ),
    (
        ROOT / "PROJECT_STATE.md",
        re.compile(r"Canonical version:\s*`([0-9]+\.[0-9]+\.[0-9]+)`"),
    ),
]

errors: list[str] = []
for path, pattern in checks:
    text = path.read_text(encoding="utf-8")
    match = pattern.search(text)
    if not match:
        errors.append(f"{path.name}: canonical version marker not found")
    elif match.group(1) != EXPECTED:
        errors.append(f"{path.name}: says {match.group(1)}, expected {EXPECTED}")

if errors:
    for err in errors:
        print(f"ERROR: {err}", file=sys.stderr)
    sys.exit(1)

# Also confirm iOS Theme.swift exposes SOUNDCLOUD preset
theme_swift = (ROOT / "ios/VibeMusic/Theme.swift").read_text(encoding="utf-8")
if '"SOUNDCLOUD"' not in theme_swift or "0xFFFF5500" not in theme_swift:
    print("ERROR: ios/VibeMusic/Theme.swift missing SOUNDCLOUD preset", file=sys.stderr)
    sys.exit(1)

print(f"docs_version_drift: OK ({EXPECTED}) + ios SOUNDCLOUD preset OK")
