package com.trustvault.access;

import java.io.IOException;
import java.util.regex.Pattern;

import com.trustvault.common.JsonErrorWriter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Spring MVC answers HEAD with the GET handler, which would authorise and write a VIEW or
 * DOWNLOAD audit event without sending the file. HEAD on content routes is refused instead.
 */
@Component
public class ContentHeadRequestFilter extends OncePerRequestFilter {

    private static final Pattern CONTENT_ROUTE = Pattern.compile("^/api/documents/[^/]+/(view|download)/?$");

    private final JsonErrorWriter errors;

    public ContentHeadRequestFilter(JsonErrorWriter errors) {
        this.errors = errors;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"HEAD".equalsIgnoreCase(request.getMethod())
                || !CONTENT_ROUTE.matcher(request.getRequestURI()).matches();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader(HttpHeaders.ALLOW, "GET");
        errors.write(response, 405, "METHOD_NOT_ALLOWED", "Use GET to open a document");
    }
}
