package com.trustvault.access;

/**
 * Everything a user can ask to do with a document.
 *
 * <p>Management operations belong to the owner. Admins may also revoke, delete, list shares
 * and read the audit trail (incident response) but may not share someone else's document,
 * and get no content access unless a document is shared with them.
 */
public enum Operation {
    READ_METADATA(false, false),
    VIEW(false, false),
    DOWNLOAD(false, false),
    SHARE(true, false),
    REVOKE(true, true),
    DELETE(true, true),
    LIST_SHARES(true, true),
    READ_AUDIT(true, true);

    private final boolean management;
    private final boolean adminAllowed;

    Operation(boolean management, boolean adminAllowed) {
        this.management = management;
        this.adminAllowed = adminAllowed;
    }

    public boolean isManagement() {
        return management;
    }

    public boolean isAdminAllowed() {
        return adminAllowed;
    }
}
