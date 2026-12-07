package com.trustvault.audit;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import com.trustvault.common.Sql;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

/** Read-only queries over the audit chain. Writing happens only in {@link AuditService}. */
@Repository
public class AuditRepository {

    private static final String VIEW_COLUMNS = "SELECT e.seq, e.id, e.actor_id, u.email AS actor_email, "
            + "u.name AS actor_name, e.action, e.document_id, d.original_filename AS document_name, "
            + "e.occurred_at, e.metadata, e.prev_hash, e.event_hash "
            + "FROM audit_events e JOIN users u ON u.id = e.actor_id "
            + "LEFT JOIN documents d ON d.id = e.document_id ";

    private final JdbcTemplate jdbc;

    public AuditRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public AuditPage pageForDocument(UUID documentId, int page, int size) {
        String document = Sql.id(documentId);
        List<AuditEventView> items = jdbc.query(
                VIEW_COLUMNS + "WHERE e.document_id = ? ORDER BY e.seq DESC LIMIT ? OFFSET ?",
                (rs, n) -> view(rs), document, size, (long) page * size);
        Long total = jdbc.queryForObject("SELECT count(*) FROM audit_events WHERE document_id = ?", Long.class,
                document);
        return new AuditPage(items, page, size, total == null ? 0 : total);
    }

    public AuditPage pageAll(int page, int size) {
        List<AuditEventView> items = jdbc.query(VIEW_COLUMNS + "ORDER BY e.seq DESC LIMIT ? OFFSET ?",
                (rs, n) -> view(rs), size, (long) page * size);
        Long total = jdbc.queryForObject("SELECT count(*) FROM audit_events", Long.class);
        return new AuditPage(items, page, size, total == null ? 0 : total);
    }

    /** Streams every event in chain order to the verifier. */
    public void forEachInOrder(Consumer<AuditEvent> consumer) {
        jdbc.query("SELECT seq, id, actor_id, action, document_id, occurred_at, metadata, prev_hash, event_hash, "
                + "event_mac FROM audit_events ORDER BY seq", (RowCallbackHandler) rs -> consumer.accept(event(rs)));
    }

    public Map<String, Object> head() {
        return jdbc.queryForMap("SELECT last_seq, last_hash FROM audit_chain_head WHERE id = 1");
    }

    private static AuditEvent event(ResultSet rs) throws SQLException {
        return new AuditEvent(
                rs.getLong("seq"),
                Sql.uuid(rs, "id"),
                Sql.uuid(rs, "actor_id"),
                AuditAction.valueOf(rs.getString("action")),
                Sql.uuid(rs, "document_id"),
                Sql.instant(rs, "occurred_at"),
                rs.getString("metadata"),
                rs.getString("prev_hash").strip(),
                rs.getString("event_hash").strip(),
                rs.getString("event_mac").strip());
    }

    private static AuditEventView view(ResultSet rs) throws SQLException {
        return new AuditEventView(
                rs.getLong("seq"),
                Sql.uuid(rs, "id"),
                Sql.uuid(rs, "actor_id"),
                rs.getString("actor_email"),
                rs.getString("actor_name"),
                rs.getString("action"),
                Sql.uuid(rs, "document_id"),
                rs.getString("document_name"),
                Sql.isoInstant(rs, "occurred_at"),
                CanonicalJson.parse(rs.getString("metadata")),
                rs.getString("prev_hash").strip(),
                rs.getString("event_hash").strip());
    }
}
