package com.trustvault.access;

import com.trustvault.sharing.Permission;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The permission table from the design: VIEW never downloads; no share grants owner operations. */
class PermissionMatrixTest {

    @Test
    void viewAllowsOnlyMetadataAndViewing() {
        assertThat(Permission.VIEW.allows(Operation.READ_METADATA)).isTrue();
        assertThat(Permission.VIEW.allows(Operation.VIEW)).isTrue();
        assertThat(Permission.VIEW.allows(Operation.DOWNLOAD)).isFalse();
    }

    @Test
    void downloadIncludesViewing() {
        assertThat(Permission.DOWNLOAD.allows(Operation.VIEW)).isTrue();
        assertThat(Permission.DOWNLOAD.allows(Operation.DOWNLOAD)).isTrue();
    }

    @Test
    void noShareLevelGrantsAnOwnerOperation() {
        for (Permission level : Permission.values()) {
            for (Operation operation : Operation.values()) {
                if (operation.isManagement()) {
                    assertThat(level.allows(operation)).as("%s allows %s", level, operation).isFalse();
                }
            }
        }
    }

    @Test
    void adminsMayNotShareOtherPeoplesDocuments() {
        assertThat(Operation.SHARE.isAdminAllowed()).isFalse();
        assertThat(Operation.REVOKE.isAdminAllowed()).isTrue();
        assertThat(Operation.DELETE.isAdminAllowed()).isTrue();
        assertThat(Operation.VIEW.isAdminAllowed()).isFalse();
    }
}
