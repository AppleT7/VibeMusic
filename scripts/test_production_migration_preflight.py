import unittest

from scripts.deploy_community_play_rate_limit_production import (
    DeploymentError,
    EXPECTED_LOCAL_VERSIONS,
    OLD_REMOTE_VERSIONS,
    RATE_LIMIT_VERSIONS,
    REPAIRED_BASE_VERSIONS,
    parse_migration_list,
)


class ProductionMigrationPreflightTests(unittest.TestCase):
    def test_cli_migration_table_parses_local_and_remote_versions(self):
        output = """        LOCAL      |     REMOTE     | TIME (UTC)
        ------------+----------------+----------------------
                     | 20261219220753 | 2026-12-19 22:07:53
        20261219200300 | 20261219200300 | 2026-12-19 20:03:00
        20261220135131 |                |
        """
        local, remote = parse_migration_list(output)
        self.assertEqual(local, {"20261219200300", "20261220135131"})
        self.assertEqual(remote, {"20261219220753", "20261219200300"})

    def test_reviewed_production_migration_sets_are_disjoint_and_complete(self):
        self.assertEqual(len(OLD_REMOTE_VERSIONS), 5)
        self.assertEqual(len(REPAIRED_BASE_VERSIONS), 7)
        self.assertEqual(len(RATE_LIMIT_VERSIONS), 6)
        self.assertEqual(EXPECTED_LOCAL_VERSIONS, REPAIRED_BASE_VERSIONS | RATE_LIMIT_VERSIONS)
        self.assertTrue(OLD_REMOTE_VERSIONS.isdisjoint(EXPECTED_LOCAL_VERSIONS))

    def test_unparseable_cli_output_fails_closed(self):
        with self.assertRaises(DeploymentError):
            parse_migration_list("Supabase CLI failed to format migration list")


if __name__ == "__main__":
    unittest.main()
