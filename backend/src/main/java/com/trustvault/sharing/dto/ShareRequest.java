package com.trustvault.sharing.dto;

import com.trustvault.sharing.Permission;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * The only inputs to sharing. There is no owner field: the owner is read from the document
 * row. Unknown fields such as a smuggled "ownerId" are rejected with 400.
 */
public record ShareRequest(
        @NotBlank @Email @Size(max = 254) String recipientEmail,
        @NotNull Permission permission) {
}
