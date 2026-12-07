-- =====================================================================
-- TrustVault: one-time local MySQL setup. Run it as the MySQL root user:
--
--     mysql -u root -p < database/setup-local.sql
--
-- (or open this file in MySQL Workbench, connected as root, and run it)
--
-- It creates two databases ("trustvault" for the app, "trustvault_test" for the
-- automated tests) and three accounts, on purpose:
--   tv_migrator  owns the schema. Only Flyway (and the tests' tamper checks) use it.
--   tv_app       is what the running application uses. It gets NO rights here.
--                Flyway migration V4__grant_app_user.sql later grants it table-level
--                rights only, and never UPDATE or DELETE on audit_events.
--   tv_test_app  the same as tv_app, for the test database.
--
-- The passwords below are LOCAL DEVELOPMENT ONLY. They match .env.local.example (copy it to .env)
-- and the test defaults. Every account can log in from this computer only ('localhost').
-- If you change a password here, change it in your .env too (DB_MIGRATOR_PASSWORD, DB_APP_PASSWORD);
-- the tests read DB_MIGRATOR_PASSWORD from .env as well. TV_TEST_APP_PASSWORD overrides tv_test_app's.
-- Never reuse these values in the cloud: there, deploy/mysql-init/ creates the accounts from .env.
-- =====================================================================

-- With binary logging on (the MySQL 8 default), a non-root account may only create
-- triggers when this is enabled. The append-only audit triggers in
-- V3__append_only_triggers.sql need it. Fine on a single, non-replicated server.
SET PERSIST log_bin_trust_function_creators = 1;

CREATE DATABASE IF NOT EXISTS trustvault
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- A separate, throwaway database for the automated integration tests (mvn verify).
-- The tests never touch "trustvault".
CREATE DATABASE IF NOT EXISTS trustvault_test
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'tv_migrator'@'localhost' IDENTIFIED BY 'TvMigrator#Local2026';
CREATE USER IF NOT EXISTS 'tv_app'@'localhost'      IDENTIFIED BY 'TvApp#Local2026';
-- The tests' own least-privilege account, the test twin of tv_app.
CREATE USER IF NOT EXISTS 'tv_test_app'@'localhost' IDENTIFIED BY 'TvTestApp#2026';

-- The throwaway test account may connect before Flyway V4 grants it table-level privileges.
GRANT SELECT ON trustvault_test.* TO 'tv_test_app'@'localhost';

-- The migrator may create and change tables in these two databases only, and pass
-- table-level rights on to tv_app / tv_test_app (WITH GRANT OPTION, used by V4).
GRANT ALL PRIVILEGES ON trustvault.*      TO 'tv_migrator'@'localhost' WITH GRANT OPTION;
GRANT ALL PRIVILEGES ON trustvault_test.* TO 'tv_migrator'@'localhost' WITH GRANT OPTION;

FLUSH PRIVILEGES;

-- Check: should list the three accounts.
SELECT user, host FROM mysql.user WHERE user IN ('tv_migrator', 'tv_app', 'tv_test_app');
