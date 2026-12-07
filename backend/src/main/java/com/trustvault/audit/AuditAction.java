package com.trustvault.audit;

/** The seven successful actions that each write exactly one chained audit event. */
public enum AuditAction {
    LOGIN,
    UPLOAD,
    SHARE,
    REVOKE,
    VIEW,
    DOWNLOAD,
    DELETE
}
