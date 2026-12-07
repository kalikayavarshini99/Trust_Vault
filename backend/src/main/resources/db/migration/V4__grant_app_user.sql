-- Table-level rights for the runtime account. ${app_role} is a Flyway placeholder, set in
-- application.yml to the full MySQL account name, e.g. 'tv_app'@'localhost'.
-- The schema owner runs this (it was granted WITH GRANT OPTION by database/setup-local.sql).
-- Nothing here gives the app DROP, ALTER, or UPDATE/DELETE on the two append-only tables.

GRANT SELECT, INSERT, UPDATE ON users            TO ${app_role};
GRANT SELECT, INSERT, UPDATE ON documents        TO ${app_role};
GRANT SELECT, INSERT, UPDATE ON shares           TO ${app_role};
GRANT SELECT, UPDATE         ON audit_chain_head TO ${app_role};

-- Append-only: read and insert, nothing else. (TRUNCATE needs DROP, which is never granted.)
GRANT SELECT, INSERT ON audit_events    TO ${app_role};
GRANT SELECT, INSERT ON security_events TO ${app_role};

-- Sessions are created, refreshed and deleted (logout, expiry clean-up).
GRANT SELECT, INSERT, UPDATE, DELETE ON SPRING_SESSION            TO ${app_role};
GRANT SELECT, INSERT, UPDATE, DELETE ON SPRING_SESSION_ATTRIBUTES TO ${app_role};
