package com.trustvault.sharing;

import com.trustvault.access.Operation;

/** What a recipient may do. DOWNLOAD includes viewing; neither includes any owner operation. */
public enum Permission {
    VIEW,
    DOWNLOAD;

    public boolean allows(Operation operation) {
        return switch (operation) {
            case READ_METADATA, VIEW -> true;
            case DOWNLOAD -> this == DOWNLOAD;
            default -> false;
        };
    }
}
