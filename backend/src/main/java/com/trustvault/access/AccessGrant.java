package com.trustvault.access;

import com.trustvault.document.Document;
import com.trustvault.sharing.Permission;

/**
 * A positive access decision: the (locked) document, why access was granted, and the share's
 * permission level when access comes from a share.
 */
public record AccessGrant(Document document, Via via, Permission permission) {

    public enum Via {
        OWNER,
        SHARE,
        ADMIN
    }
}
