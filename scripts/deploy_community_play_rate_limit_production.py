#!/usr/bin/env python3
"""Guarded two-phase deployment for the production community play limiter.

No database change is made by default. Every mutating phase requires the exact
production project reference as an explicit confirmation.
"""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
from pathlib import Path
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[1]
PROJECT_REF = "vzipjvkubxqrnwjslaux"
PRODUCTION_URL = f"https://{PROJECT_REF}.supabase.co"

OLD_REMOTE_VERSIONS = {
    "20261219220753", "20261219220811", "20261219220841",
    "20261219220845", "20261219222005",
}
REPAIRED_BASE_VERSIONS = {
    "20261219200300", "20261219200444", "20261219200516",
    "20261219203457", "20261219235909", "20261220000142",
    "20261220010000",
}
RATE_LIMIT_VERSIONS = {
    "20261220135131", "20261220135422", "20261220135554",
    "20261220140213", "20261220223628", "20261220223947",
}
EXPECTED_LOCAL_VERSIONS = REPAIRED_BASE_VERSIONS | RATE_LIMIT_VERSIONS
VERSION_RE = re.compile(r"(?<!\\d)(\\d{14})(?!\\d)")


class DeploymentError(RuntimeError):
    pass


def run_cli(args: list[str], *, capture: bool = False) -> str:
    command = ["supabase", *args]
    print("+ " + " ".join(command), flush=True)
    try:
        result = subprocess.run(
            command,
            cwd=ROOT,
            check=True,
            text=True,
            stdout=subprocess.PIPE if capture else None,
            stderr=subprocess.PIPE if capture else None,
        )
    except FileNotFoundError as exc:
        raise DeploymentError("Supabase CLI not found; install it and check supabase --version.") from exc
    except subprocess.CalledProcessError as exc:
        if capture:
            if exc.stdout:
                print(exc.stdout, end="")
            if exc.stderr:
                print(exc.stderr, file=sys.stderr, end="")
        raise DeploymentError(f"Supabase CLI command failed with exit code {exc.returncode}.") from exc

    if capture:
        output = result.stdout or ""
        if result.stderr:
            print(result.stderr, file=sys.stderr, end="")
        return output
    return ""


def parse_migration_list(output: str) -> tuple[set[str], set[str]]:
    """Parse the CLI LOCAL | REMOTE | TIME table."""
    local: set[str] = set()
    remote: set[str] = set()
    for line in output.splitlines():
        cells = re.split(r"[│|]", line)
        if len(cells) < 2:
            continue
        left = VERSION_RE.findall(cells[0])
        right = VERSION_RE.findall(cells[1])
        if left:
            local.add(left[0])
        if right:
            remote.add(right[0])
    if not local and not remote:
        raise DeploymentError("Could not parse migration list output; stop and inspect the CLI version.")
    return local, remote


def migration_state() -> tuple[set[str], set[str]]:
    output = run_cli(["migration", "list"], capture=True)
    local, remote = parse_migration_list(output)
    print(output, end="")
    return local, remote


def require_environment(*, require_http: bool = False) -> None:
    required = ["SUPABASE_ACCESS_TOKEN", "SUPABASE_DB_PASSWORD"]
    if require_http:
        required += ["SUPABASE_ANON_KEY"]
    missing = [key for key in required if not os.environ.get(key, "").strip()]
    if missing:
        raise DeploymentError(
            "Missing environment variables: " + ", ".join(missing)
            + ". Keep credentials in your local shell; never commit them."
        )
    if require_http:
        url = os.environ.get("SUPABASE_URL", PRODUCTION_URL).strip().rstrip("/")
        host = urlparse(url).hostname
        if host != f"{PROJECT_REF}.supabase.co":
            raise DeploymentError(f"SUPABASE_URL must target production project {PROJECT_REF}, not {host!r}.")


def link_production() -> None:
    require_environment()
    run_cli(["--version"])
    repair_help = run_cli(["migration", "repair", "--help"], capture=True)
    push_help = run_cli(["db", "push", "--help"], capture=True)
    if "--status" not in repair_help:
        raise DeploymentError("Installed CLI does not expose migration repair --status.")
    if "--dry-run" not in push_help:
        raise DeploymentError("Installed CLI does not expose db push --dry-run; upgrade the CLI.")
    run_cli(["link", "--project-ref", PROJECT_REF])


def validate_local_versions(local: set[str]) -> None:
    file_versions = {
        path.name[:14]
        for path in (ROOT / "supabase" / "migrations").glob("*.sql")
        if re.fullmatch(r"\\d{14}", path.name[:14])
    }
    if file_versions != EXPECTED_LOCAL_VERSIONS or local != EXPECTED_LOCAL_VERSIONS:
        raise DeploymentError(
            "Local migration set differs from the reviewed production plan. "
            f"Missing files: {sorted(EXPECTED_LOCAL_VERSIONS - file_versions)}; "
            f"unexpected files: {sorted(file_versions - EXPECTED_LOCAL_VERSIONS)}; "
            f"CLI-local versions: {sorted(local)}."
        )


def require_confirmation(value: str) -> None:
    if value != PROJECT_REF:
        raise DeploymentError(
            f"Refusing production mutation. Re-run with --confirm-production-ref {PROJECT_REF}."
        )


def preflight() -> None:
    link_production()
    local, remote = migration_state()
    validate_local_versions(local)
    if remote == OLD_REMOTE_VERSIONS:
        print("Read-only preflight passed. Run --repair-history next.")
    elif remote == REPAIRED_BASE_VERSIONS:
        print("Read-only preflight passed. History is aligned; six rate-limit migrations remain.")
    elif remote == EXPECTED_LOCAL_VERSIONS:
        print("Read-only preflight passed. All repository migrations are already applied.")
    else:
        raise DeploymentError(
            "Production history is not in a reviewed safe state. Remote versions: "
            + ", ".join(sorted(remote))
        )


def repair_history(confirmation: str) -> None:
    require_confirmation(confirmation)
    link_production()
    local, remote = migration_state()
    validate_local_versions(local)

    if remote == OLD_REMOTE_VERSIONS:
        run_cli([
            "migration", "repair", *sorted(OLD_REMOTE_VERSIONS),
            "--status", "reverted",
        ])
        run_cli([
            "migration", "repair", *sorted(REPAIRED_BASE_VERSIONS),
            "--status", "applied",
        ])
    elif remote == REPAIRED_BASE_VERSIONS:
        print("History is already repaired; no rows will be changed.")
    else:
        raise DeploymentError(
            "History repair is allowed only from the exact reviewed preflight state. "
            "Remote versions: " + ", ".join(sorted(remote))
        )

    local_after, remote_after = migration_state()
    validate_local_versions(local_after)
    if remote_after != REPAIRED_BASE_VERSIONS:
        raise DeploymentError(
            "History repair did not produce the expected seven applied base versions. "
            "Remote versions: " + ", ".join(sorted(remote_after))
        )
    print("Migration history aligned. This phase did not execute application schema SQL.")


def apply_rate_limits(confirmation: str) -> None:
    require_confirmation(confirmation)
    require_environment(require_http=True)
    link_production()
    local, remote = migration_state()
    validate_local_versions(local)

    if remote == EXPECTED_LOCAL_VERSIONS:
        print("All six rate-limit migrations are already marked applied; verifying HTTP only.")
    else:
        if remote != REPAIRED_BASE_VERSIONS:
            raise DeploymentError(
                "Refusing db push until the seven reviewed base migrations are applied. "
                "Run --repair-history first."
            )
        pending = local - remote
        if pending != RATE_LIMIT_VERSIONS:
            raise DeploymentError(
                "Refusing db push because pending migrations are not exactly the six "
                "rate-limit files: " + ", ".join(sorted(pending))
            )

        print("\nReview the dry-run output. It must list only the six rate-limit migrations.")
        run_cli(["db", "push", "--dry-run"])
        answer = input(f"Type APPLY-{PROJECT_REF} to execute the six pending migrations: ").strip()
        if answer != f"APPLY-{PROJECT_REF}":
            raise DeploymentError("Migration push cancelled; no rate-limit migration was applied.")
        run_cli(["db", "push"])

    _, remote_after = migration_state()
    if remote_after != EXPECTED_LOCAL_VERSIONS:
        raise DeploymentError(
            "Post-push migration history does not match all 13 repository versions: "
            + ", ".join(sorted(remote_after))
        )

    env = os.environ.copy()
    env["SUPABASE_URL"] = PRODUCTION_URL
    result = subprocess.run(
        [sys.executable, str(ROOT / "scripts" / "test_community_play_rate_limit_staging.py")],
        cwd=ROOT,
        env=env,
    )
    if result.returncode:
        raise DeploymentError(
            "Production HTTP smoke test failed. Do not publish the PWA until the response is diagnosed."
        )
    print("Production rate limiter is installed and the real HTTP 429 smoke test passed.")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--preflight", action="store_true", help="Read-only production migration check (default).")
    mode.add_argument("--repair-history", action="store_true", help="Repair only the reviewed migration-history rows.")
    mode.add_argument("--apply-rate-limits", action="store_true", help="Apply only the six rate-limit migrations.")
    parser.add_argument("--confirm-production-ref", default="", help=f"Must equal {PROJECT_REF} for mutations.")
    args = parser.parse_args()

    try:
        if args.repair_history:
            repair_history(args.confirm_production_ref)
        elif args.apply_rate_limits:
            apply_rate_limits(args.confirm_production_ref)
        else:
            preflight()
        return 0
    except DeploymentError as exc:
        print(f"Production deployment stopped safely: {exc}", file=sys.stderr)
        return 2
    except KeyboardInterrupt:
        print("Interrupted. Inspect supabase migration list before retrying.", file=sys.stderr)
        return 130


if __name__ == "__main__":
    sys.exit(main())
