-- Wipes ONLY the database used by the integration tests (`mvn verify`). Run it as root
-- (or as tv_migrator):
--     mysql -u root -p < database/reset-test-db.sql
-- The next test run re-creates every table through Flyway.
-- Use it if a test run was interrupted half-way through a tamper test.
DROP DATABASE IF EXISTS trustvault_test;
CREATE DATABASE trustvault_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
