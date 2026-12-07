package com.trustvault.common;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * JDBC conversions for MySQL, used by every hand-written query.
 *
 * <p>IDs are stored as CHAR(36) strings, so they are bound with {@link #id(UUID)} and read back
 * with {@link #uuid(ResultSet, String)}. Every timestamp is a DATETIME(6) column holding UTC.
 * Binding a {@link LocalDateTime} (rather than a Timestamp or OffsetDateTime) makes the MySQL
 * driver write and read the value exactly as given, with no time-zone conversion. The audit
 * hash depends on that: the time read back must be the time that was hashed.
 */
public final class Sql {

    private Sql() {
    }

    /** A UUID as the CHAR(36) value stored in the database; null stays null. */
    public static String id(UUID value) {
        return value == null ? null : value.toString();
    }

    public static UUID uuid(ResultSet rs, String column) throws SQLException {
        String value = rs.getString(column);
        return value == null ? null : UUID.fromString(value.strip());
    }

    /** An instant as the UTC wall-clock value stored in a DATETIME(6) column. */
    public static LocalDateTime utc(Instant value) {
        return value == null ? null : LocalDateTime.ofInstant(value, ZoneOffset.UTC);
    }

    public static Instant instant(ResultSet rs, String column) throws SQLException {
        LocalDateTime value = rs.getObject(column, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    /** ISO-8601 text for API responses, for example 2026-12-06T09:15:30.123456Z; null stays null. */
    public static String isoInstant(ResultSet rs, String column) throws SQLException {
        Instant value = instant(rs, column);
        return value == null ? null : value.toString();
    }
}
