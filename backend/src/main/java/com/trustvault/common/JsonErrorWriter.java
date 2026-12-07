package com.trustvault.common;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Component;

/** Writes the standard error JSON from filters, where no controller advice runs. */
@Component
public class JsonErrorWriter {

    public void write(HttpServletResponse response, int status, String code, String message) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String body = "{\"status\":" + status
                + ",\"error\":" + JsonText.quote(code)
                + ",\"message\":" + JsonText.quote(message)
                + ",\"requestId\":" + JsonText.quote(RequestIdFilter.currentId()) + "}";
        response.getWriter().write(body);
    }
}
