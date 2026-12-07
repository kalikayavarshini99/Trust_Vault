package com.trustvault.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import com.trustvault.support.ApiClient.Response;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the whole application on a random port against your local MySQL (database
 * trustvault_test). All integration test classes share one application context and one
 * database; each test creates its own users and documents, so tests never depend on each
 * other's data.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class IntegrationTestBase {

    protected static final String PASSWORD = "Correct-Horse-Battery-42";
    protected static final String ADMIN_EMAIL = "admin@test.local";
    protected static final String ADMIN_PASSWORD = "AdminTestPass!2026";

    private static final Path STORAGE_DIR = tempDir("tv-docs");
    private static final Path ANCHOR_DIR = tempDir("tv-anchor");

    @DynamicPropertySource
    static void databaseAndStorage(DynamicPropertyRegistry registry) {
        TestDatabase db = TestDatabase.get();
        registry.add("spring.datasource.url", db::jdbcUrl);
        registry.add("spring.datasource.username", () -> TestDatabase.APP_USER);
        registry.add("spring.datasource.password", db::appPassword);
        registry.add("spring.flyway.user", db::ownerUser);
        registry.add("spring.flyway.password", db::ownerPassword);
        registry.add("spring.flyway.placeholders.app_role", () -> TestDatabase.APP_ACCOUNT);
        registry.add("trustvault.storage.local-dir", STORAGE_DIR::toString);
        registry.add("trustvault.audit.anchor-local-dir", ANCHOR_DIR::toString);
    }

    @LocalServerPort
    protected int port;

    /** Connected as tv_test_app, the same least-privilege account type the application uses. */
    @Autowired
    protected JdbcTemplate jdbc;

    protected ApiClient client() {
        return new ApiClient("http://localhost:" + port);
    }

    protected static String uniqueEmail(String label) {
        return label + "-" + UUID.randomUUID().toString().substring(0, 8) + "@test.local";
    }

    /** A registered, signed-in user with their own cookie jar. */
    protected record TestUser(UUID id, String email, ApiClient api) {
    }

    protected TestUser signUp(String label) {
        ApiClient api = client();
        String email = uniqueEmail(label);
        assertThat(api.register("User " + label, email, PASSWORD).status()).isEqualTo(201);
        Response login = api.login(email, PASSWORD);
        assertThat(login.status()).as("login of %s", email).isEqualTo(200);
        return new TestUser(login.id(), email, api);
    }

    protected TestUser signInAdmin() {
        ApiClient api = client();
        Response login = api.login(ADMIN_EMAIL, ADMIN_PASSWORD);
        assertThat(login.status()).isEqualTo(200);
        return new TestUser(login.id(), ADMIN_EMAIL, api);
    }

    protected static byte[] pdf(String text) {
        return ("%PDF-1.4\n% " + text + "\n1 0 obj << >> endobj\n%%EOF\n").getBytes(StandardCharsets.UTF_8);
    }

    protected UUID upload(TestUser owner, String fileName, byte[] content) {
        Response response = owner.api().upload("/api/documents", fileName, "application/octet-stream", content);
        assertThat(response.status()).as(response.text()).isEqualTo(201);
        return response.id();
    }

    protected UUID uploadPdf(TestUser owner) {
        return upload(owner, "report-" + UUID.randomUUID().toString().substring(0, 6) + ".pdf", pdf("confidential"));
    }

    protected void share(TestUser owner, UUID documentId, TestUser recipient, String permission) {
        Response response = owner.api().postJson("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", recipient.email(), "permission", permission));
        assertThat(response.status()).as(response.text()).isEqualTo(201);
    }

    protected void revoke(TestUser owner, UUID documentId, TestUser recipient) {
        Response response = owner.api().delete("/api/documents/" + documentId + "/shares/" + recipient.id());
        assertThat(response.status()).as(response.text()).isEqualTo(204);
    }

    protected long auditCount() {
        return jdbc.queryForObject("SELECT count(*) FROM audit_events", Long.class);
    }

    protected long auditCount(UUID actorId, String action, UUID documentId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM audit_events WHERE actor_id = ? AND action = ? AND document_id = ?", Long.class,
                uuid(actorId), action, uuid(documentId));
    }

    protected long securityEventCount(UUID actorId, UUID documentId) {
        return jdbc.queryForObject("SELECT count(*) FROM security_events WHERE actor_id = ? AND document_id = ?",
                Long.class, uuid(actorId), uuid(documentId));
    }

    /**
     * Only for tamper tests: the schema owner (tv_migrator), which holds every table privilege
     * and can drop the append-only triggers, i.e. an attacker who got past the application.
     */
    protected JdbcTemplate superuserJdbc() {
        TestDatabase db = TestDatabase.get();
        return new JdbcTemplate(new DriverManagerDataSource(db.jdbcUrl(), db.ownerUser(), db.ownerPassword()));
    }

    protected static Path storageDir() {
        return STORAGE_DIR;
    }

    /** IDs are CHAR(36) text in MySQL: bind and compare them as strings. */
    protected static String uuid(UUID value) {
        return value == null ? null : value.toString();
    }

    private static Path tempDir(String prefix) {
        try {
            return Files.createTempDirectory(prefix);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
