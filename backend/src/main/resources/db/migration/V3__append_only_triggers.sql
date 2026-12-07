-- Defence in depth for G5. The app user already lacks UPDATE/DELETE on these tables
-- (see V4). These triggers also stop the migrator account, unless someone drops them
-- first, which the audit hash chain then exposes.
-- TRUNCATE does not fire triggers in MySQL; it needs the DROP privilege, which tv_app never has.

CREATE TRIGGER trg_audit_events_block_update BEFORE UPDATE ON audit_events
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_events is append-only: UPDATE is not allowed';

CREATE TRIGGER trg_audit_events_block_delete BEFORE DELETE ON audit_events
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_events is append-only: DELETE is not allowed';

CREATE TRIGGER trg_security_events_block_update BEFORE UPDATE ON security_events
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'security_events is append-only: UPDATE is not allowed';

CREATE TRIGGER trg_security_events_block_delete BEFORE DELETE ON security_events
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'security_events is append-only: DELETE is not allowed';
