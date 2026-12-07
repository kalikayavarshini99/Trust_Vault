package com.trustvault.support;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import tools.jackson.databind.json.JsonMapper;

/**
 * A browser-like client for integration tests: real HTTP to the running server, its own cookie
 * jar (session + XSRF-TOKEN), and the X-XSRF-TOKEN header on unsafe methods, like the React app.
 * Tests never use mock users: every request goes through the real session and CSRF code.
 */
public final class ApiClient {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final String baseUrl;
    private final Map<String, String> cookies = new ConcurrentHashMap<>();

    public ApiClient(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public record Response(int status, byte[] body, HttpHeaders headers) {

        public String text() {
            return new String(body, StandardCharsets.UTF_8);
        }

        @SuppressWarnings("unchecked")
        public Map<String, Object> json() {
            return JSON.readValue(body, Map.class);
        }

        @SuppressWarnings("unchecked")
        public List<Map<String, Object>> jsonList() {
            return JSON.readValue(body, List.class);
        }

        public String header(String name) {
            return headers.firstValue(name).orElse(null);
        }

        public UUID id() {
            return UUID.fromString((String) json().get("id"));
        }
    }

    // ---- auth helpers -------------------------------------------------------------------

    public Response csrf() {
        return get("/api/auth/csrf");
    }

    public Response register(String name, String email, String password) {
        ensureCsrf();
        return postJson("/api/auth/register", Map.of("name", name, "email", email, "password", password));
    }

    public Response login(String email, String password) {
        ensureCsrf();
        return postJson("/api/auth/login", Map.of("email", email, "password", password));
    }

    public Response logout() {
        return postJson("/api/auth/logout", Map.of());
    }

    // ---- verbs --------------------------------------------------------------------------

    public Response get(String path) {
        return send("GET", path, BodyPublishers.noBody(), null, Map.of(), true);
    }

    public Response get(String path, Map<String, String> headers) {
        return send("GET", path, BodyPublishers.noBody(), null, headers, true);
    }

    public Response head(String path) {
        return send("HEAD", path, BodyPublishers.noBody(), null, Map.of(), true);
    }

    public Response delete(String path) {
        ensureCsrf();
        return send("DELETE", path, BodyPublishers.noBody(), null, Map.of(), true);
    }

    public Response put(String path, Object body) {
        ensureCsrf();
        return send("PUT", path, BodyPublishers.ofString(JSON.writeValueAsString(body)), "application/json", Map.of(), true);
    }

    public Response postJson(String path, Object body) {
        ensureCsrf();
        return send("POST", path, BodyPublishers.ofString(JSON.writeValueAsString(body)), "application/json", Map.of(), true);
    }

    /** Same POST, but without the CSRF header: what a forged cross-site request looks like. */
    public Response postJsonWithoutCsrf(String path, Object body) {
        return send("POST", path, BodyPublishers.ofString(JSON.writeValueAsString(body)), "application/json", Map.of(), false);
    }

    public Response upload(String path, String fileName, String contentType, byte[] content) {
        ensureCsrf();
        String boundary = "tvboundary" + UUID.randomUUID().toString().replace("-", "");
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        String head = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"" + fileName + "\"\r\n"
                + "Content-Type: " + contentType + "\r\n\r\n";
        body.writeBytes(head.getBytes(StandardCharsets.UTF_8));
        body.writeBytes(content);
        body.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return send("POST", path, BodyPublishers.ofByteArray(body.toByteArray()),
                "multipart/form-data; boundary=" + boundary, Map.of(), true);
    }

    /** Opens a streaming GET; the caller reads the body at its own pace. */
    public HttpResponse<InputStream> openStream(String path) {
        try {
            HttpRequest request = builder(path, Map.of()).GET().build();
            HttpResponse<InputStream> response = HTTP.send(request, BodyHandlers.ofInputStream());
            captureCookies(response.headers());
            return response;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    // ---- cookie jar ---------------------------------------------------------------------

    public Map<String, String> cookies() {
        return new LinkedHashMap<>(cookies);
    }

    public void replaceCookies(Map<String, String> replacement) {
        cookies.clear();
        cookies.putAll(replacement);
    }

    public void setCookie(String name, String value) {
        cookies.put(name, value);
    }

    public String cookie(String name) {
        return cookies.get(name);
    }

    // ---- internals ----------------------------------------------------------------------

    private void ensureCsrf() {
        if (!cookies.containsKey("XSRF-TOKEN")) {
            csrf();
        }
    }

    private Response send(String method, String path, BodyPublisher body, String contentType,
            Map<String, String> headers, boolean withCsrf) {
        HttpRequest.Builder builder = builder(path, headers).method(method, body);
        if (contentType != null) {
            builder.header("Content-Type", contentType);
        }
        boolean unsafe = !method.equals("GET") && !method.equals("HEAD");
        if (unsafe && withCsrf && cookies.containsKey("XSRF-TOKEN")) {
            builder.header("X-XSRF-TOKEN", cookies.get("XSRF-TOKEN"));
        }
        try {
            HttpResponse<byte[]> response = HTTP.send(builder.build(), BodyHandlers.ofByteArray());
            captureCookies(response.headers());
            return new Response(response.statusCode(), response.body() == null ? new byte[0] : response.body(),
                    response.headers());
        } catch (IOException e) {
            throw new IllegalStateException(method + " " + path + " failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private HttpRequest.Builder builder(String path, Map<String, String> headers) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(Duration.ofSeconds(60));
        if (!cookies.isEmpty()) {
            StringBuilder header = new StringBuilder();
            cookies.forEach((name, value) -> header.append(header.isEmpty() ? "" : "; ").append(name).append('=').append(value));
            builder.header("Cookie", header.toString());
        }
        headers.forEach(builder::header);
        return builder;
    }

    private void captureCookies(HttpHeaders headers) {
        for (String setCookie : headers.allValues("set-cookie")) {
            String pair = setCookie.split(";", 2)[0];
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String name = pair.substring(0, eq).strip();
            String value = pair.substring(eq + 1).strip();
            String lower = setCookie.toLowerCase(Locale.ROOT);
            if (value.isEmpty() || lower.contains("max-age=0")) {
                cookies.remove(name);
            } else {
                cookies.put(name, value);
            }
        }
    }
}
