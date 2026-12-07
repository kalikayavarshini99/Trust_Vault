package com.trustvault.common;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/** The single error shape every endpoint returns. Never carries stack traces or SQL. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(int status, String error, String message, String requestId,
        Map<String, String> fieldErrors) {

    public static ErrorResponse of(int status, String error, String message) {
        return new ErrorResponse(status, error, message, RequestIdFilter.currentId(), null);
    }
}
