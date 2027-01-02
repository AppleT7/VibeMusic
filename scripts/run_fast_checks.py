#!/usr/bin/env python3
"""Run the fast, offline verification suite from the cross-platform CI PWA job.

Mirrors `.github/workflows/cross-platform-ci.yml` (the `pwa` job): release
version sync, JavaScript syntax checks, PWA Node unit tests, Python compile and
unit tests, and the static `scripts/check_*.py` guards. Network/staging helpers
(`scripts/test_*_staging.py`, `scripts/deploy_*.py`) are only byte-compiled,
exactly as in CI, so no credentials are required.

CI syncs `release-version.txt` into the platform files before testing. This
runner does the same, but restores those files afterwards so the working tree
stays untouched; bytecode is written to a temporary directory for the same
reason.

Usage:
    python3 scripts/run_fast_checks.py              # all fast offline checks
    python3 scripts/run_fast_checks.py --ci-only    # only the CI pwa job steps
    python3 scripts/run_fast_checks.py --no-sync    # skip the version sync step
    python3 scripts/run_fast_checks.py --list       # show steps without running
    python3 scripts/run_fast_checks.py --verbose    # stream step output
"""

from __future__ import annotations

import argparse
import os
import shutil
import subprocess
import sys
import tempfile
import time
from dataclasses import dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SCRIPTS = ROOT / "scripts"
OUTPUT_TAIL_LINES = 20

# Files rewritten by scripts/sync_release_version.py, snapshotted and restored
# so the fast checks leave the working tree unchanged.
VERSION_FILES = (
    "app/build.gradle.kts",
    "desktop/build.gradle.kts",
    "ios/project.yml",
    "ios/VibeMusic/AppConfig.swift",
    "web-pwa/js/util.js",
)

# Static guards executed by the CI `pwa` job, in CI order.
CI_CHECK_SCRIPTS = (
    "check_library_sync_schema.py",
    "check_android_library_migration.py",
    "check_android_library_sync_outbox.py",
    "check_staging_build_isolation.py",
    "check_ios_equalizer_integration.py",
    "check_ios_library_sync_durability.py",
    "check_ios_local_audio_import.py",
    "check_ios_parity_guards.py",
    "check_ios_clean_errors.py",
    "check_community_play_rate_limit.py",
    "check_desktop_backend_reset.py",
    "check_desktop_community_diagnostics.py",
    "check_desktop_eq_preset_parity.py",
    "check_docs_version_drift.py",
)

# Byte-compiled by CI without being executed (they need staging credentials).
COMPILE_ONLY_SCRIPTS = (
    "test_library_sync_staging.py",
    "test_community_play_rate_limit_staging.py",
    "deploy_community_play_rate_limit_production.py",
    "test_production_migration_preflight.py",
)


@dataclass(frozen=True)
class Step:
    name: str
    commands: tuple[tuple[str, ...], ...]


@dataclass(frozen=True)
class Result:
    step: Step
    status: str
    duration: float
    detail: str = ""


def python(*args: str) -> tuple[str, ...]:
    return (sys.executable, *args)


def js_syntax_steps() -> list[Step]:
    steps: list[Step] = []
    js_dir = ROOT / "web-pwa/js"
    js_files = sorted(str(path.relative_to(ROOT)) for path in js_dir.rglob("*.js"))
    if js_files:
        steps.append(
            Step(
                f"JS syntax: web-pwa/js ({len(js_files)} files)",
                tuple(("node", "--check", path) for path in js_files),
            )
        )
    for name in ("web-pwa/config.js", "web-pwa/config.example.js", "web-pwa/sw.js"):
        if (ROOT / name).is_file():
            steps.append(Step(f"JS syntax: {name}", (("node", "--check", name),)))
    return steps


def build_steps(*, sync: bool, ci_only: bool) -> list[Step]:
    steps: list[Step] = []
    if sync:
        steps.append(Step("sync release version (restored after run)", (python("scripts/sync_release_version.py"),)))
    steps.extend(js_syntax_steps())

    tests = sorted(str(path.relative_to(ROOT)) for path in (ROOT / "web-pwa/tests").glob("*.test.cjs"))
    if tests:
        steps.append(Step(f"PWA unit tests ({len(tests)} files)", (("node", "--test", *tests),)))

    steps.append(Step("release version sync tests", (python("scripts/test_release_version_sync.py"),)))
    steps.append(
        Step(
            f"byte-compile staging helpers ({len(COMPILE_ONLY_SCRIPTS)} files)",
            (python("-m", "py_compile", *(f"scripts/{name}" for name in COMPILE_ONLY_SCRIPTS)),),
        )
    )
    steps.append(
        Step(
            "production migration preflight tests",
            (python("-m", "unittest", "scripts.test_production_migration_preflight"),),
        )
    )

    for name in CI_CHECK_SCRIPTS:
        steps.append(Step(f"scripts/{name}", (python(f"scripts/{name}"),)))

    if not ci_only:
        extra = sorted(
            path.name for path in SCRIPTS.glob("check_*.py") if path.name not in CI_CHECK_SCRIPTS
        )
        for name in extra:
            steps.append(Step(f"scripts/{name} (extra static guard)", (python(f"scripts/{name}"),)))

    return steps


def snapshot_version_files() -> dict[str, bytes]:
    return {
        name: (ROOT / name).read_bytes()
        for name in VERSION_FILES
        if (ROOT / name).is_file()
    }


def restore_version_files(snapshot: dict[str, bytes]) -> list[str]:
    restored = []
    for name, original in snapshot.items():
        path = ROOT / name
        if path.is_file() and path.read_bytes() != original:
            path.write_bytes(original)
            restored.append(name)
    return restored


def run_step(step: Step, *, verbose: bool, env: dict[str, str]) -> Result:
    started = time.monotonic()
    for command in step.commands:
        shown = " ".join(command)
        if verbose:
            print(f"    $ {shown}", flush=True)
        completed = subprocess.run(
            command,
            cwd=ROOT,
            env=env,
            text=True,
            errors="replace",
            capture_output=not verbose,
        )
        if completed.returncode != 0:
            detail = f"$ {shown} exited with {completed.returncode}"
            if not verbose:
                output = f"{completed.stdout or ''}{completed.stderr or ''}".strip()
                if output:
                    tail = "\n".join(output.splitlines()[-OUTPUT_TAIL_LINES:])
                    detail = f"{detail}\n{tail}"
            return Result(step, "FAIL", time.monotonic() - started, detail)
    return Result(step, "PASS", time.monotonic() - started)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Run the fast offline checks from the cross-platform CI PWA job.",
    )
    parser.add_argument("--ci-only", action="store_true", help="run only the CI pwa job steps")
    parser.add_argument("--no-sync", action="store_true", help="skip the release version sync step")
    parser.add_argument("--list", action="store_true", help="list the steps without running them")
    parser.add_argument("--verbose", action="store_true", help="stream the output of every step")
    args = parser.parse_args(argv)

    steps = build_steps(sync=not args.no_sync, ci_only=args.ci_only)

    if args.list:
        for step in steps:
            print(step.name)
        print(f"\n{len(steps)} steps")
        return 0

    if shutil.which("node") is None:
        print("error: node is required for the PWA syntax and unit test steps", file=sys.stderr)
        return 2

    snapshot = snapshot_version_files() if not args.no_sync else {}
    results: list[Result] = []
    restored: list[str] = []
    print(f"Fast checks — {len(steps)} steps\n")
    try:
        with tempfile.TemporaryDirectory(prefix="vibemusic-fast-checks-") as cache_dir:
            env = {**os.environ, "PYTHONPYCACHEPREFIX": cache_dir}
            for step in steps:
                result = run_step(step, verbose=args.verbose, env=env)
                results.append(result)
                print(f"  {result.status:<4}  {step.name:<52} {result.duration:5.1f}s", flush=True)
                if result.detail:
                    for line in result.detail.splitlines():
                        print(f"        {line}")
    finally:
        restored = restore_version_files(snapshot)

    failed = [result for result in results if result.status == "FAIL"]
    passed = len(results) - len(failed)
    elapsed = sum(result.duration for result in results)

    print()
    if restored:
        print(f"Restored {len(restored)} version file(s) touched by the sync step.")
    if failed:
        print(f"Fast checks failed: {passed} passed, {len(failed)} failed in {elapsed:.1f}s")
        print("Failed steps: " + ", ".join(result.step.name for result in failed))
        return 1
    print(f"Fast checks passed: {passed} steps in {elapsed:.1f}s")
    return 0


if __name__ == "__main__":
    sys.exit(main())
