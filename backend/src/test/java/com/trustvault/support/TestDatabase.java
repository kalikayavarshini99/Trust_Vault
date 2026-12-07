package com.trustvault.support;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * The MySQL server used by the integration tests: the one installed on your computer, no Docker.
 *
 * <p>{@code database/setup-local.sql} creates everything needed once: the {@code trustvault_test}
 * database, the schema owner {@code tv_migrator} and the least-privilege test account
 * {@code tv_test_app}. Flyway runs as the schema owner; the application under test connects as
 * {@code tv_test_app}, exactly like production, so the privilege tests are meaningful.
 *
 * <p>The schema owner's password is the one you already keep in the project's {@code .env} file
 * ({@code DB_MIGRATOR_PASSWORD}), because the same {@code tv_migrator} account owns both databases.
 * Order of lookup: environment variable TV_TEST_DB_PASSWORD, environment variable
 * DB_MIGRATOR_PASSWORD, DB_MIGRATOR_PASSWORD in {@code .env}, then the setup-local.sql default.
 * TV_TEST_DB_URL, TV_TEST_DB_USER and TV_TEST_APP_PASSWORD override the other defaults.
 */
public final class TestDatabase {

    public static final String APP_USER = "tv_test_app";
    /** The full MySQL account name that V4__grant_app_user.sql grants rights to. */
    public static final String APP_ACCOUNT = "'" + APP_USER + "'@'localhost'";

    private static final String DEFAULT_URL = "jdbc:mysql://localhost:3306/trustvault_test"
            + "?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true"
            + "&sslMode=PREFERRED&allowPublicKeyRetrieval=true";

    private static TestDatabase instance;

    private final String jdbcUrl;
    private final String ownerUser;
    private final String ownerPassword;
    private final String appPassword;

    private TestDatabase(String jdbcUrl, String ownerUser, String ownerPassword, String appPassword) {
        this.jdbcUrl = jdbcUrl;
        this.ownerUser = ownerUser;
        this.ownerPassword = ownerPassword;
        this.appPassword = appPassword;
    }

    public static synchronized TestDatabase get() {
        if (instance == null) {
            instance = new TestDatabase(
                    env("TV_TEST_DB_URL", DEFAULT_URL),
                    env("TV_TEST_DB_USER", "tv_migrator"),
                    env("TV_TEST_DB_PASSWORD",
                            env("DB_MIGRATOR_PASSWORD", DotEnv.get("DB_MIGRATOR_PASSWORD", "TvMigrator#Local2026"))),
                    env("TV_TEST_APP_PASSWORD", "TvTestApp#2026"));
            instance.refuseDevelopmentDatabase();
            instance.checkConnections();
        }
        return instance;
    }

    /** The tamper tests drop triggers and rewrite rows: never let them near the real database. */
    private void refuseDevelopmentDatabase() {
        String path = jdbcUrl.contains("?") ? jdbcUrl.substring(0, jdbcUrl.indexOf('?')) : jdbcUrl;
        if (!path.endsWith("_test")) {
            throw new IllegalStateException("Integration tests must use a database whose name ends in _test, not "
                    + path + ". Check TV_TEST_DB_URL.");
        }
    }

    private void checkConnections() {
        check(ownerUser, ownerPassword, "TV_TEST_DB_USER / TV_TEST_DB_PASSWORD");
        check(APP_USER, appPassword, "TV_TEST_APP_PASSWORD");
    }

    private void check(String user, String password, String variables) {
        try (Connection ignored = DriverManager.getConnection(jdbcUrl, user, password)) {
            // connected: nothing else to do
        } catch (SQLException e) {
            throw new IllegalStateException("""
                    Integration tests could not log in to MySQL at %s as '%s'.
                    1. Is MySQL running?
                    2. Did you run database/setup-local.sql once, as root? It creates the trustvault_test
                       database and the tv_migrator and tv_test_app accounts.
                    3. If you changed the passwords there, put the tv_migrator one in .env as
                       DB_MIGRATOR_PASSWORD (or set %s).
                    MySQL said: %s""".formatted(jdbcUrl, user, variables, e.getMessage()), e);
        }
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value.strip();
    }

    public String jdbcUrl() {
        return jdbcUrl;
    }

    public String ownerUser() {
        return ownerUser;
    }

    public String ownerPassword() {
        return ownerPassword;
    }

    public String appPassword() {
        return appPassword;
    }
}
