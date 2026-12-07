package com.trustvault;

import java.util.Map;
import java.util.UUID;

import com.trustvault.support.ApiClient;
import com.trustvault.support.ApiClient.Response;
import com.trustvault.support.IntegrationTestBase;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Registration, sign-in, sessions, CSRF and rate limiting, through real HTTP. */
class AuthFlowIT extends IntegrationTestBase {

    @Test
    void registerSignInReadProfileAndSignOut() {
        ApiClient api = client();
        String email = uniqueEmail("auth");
        assertThat(api.register("Asha", email, PASSWORD).status()).isEqualTo(201);

        Response login = api.login(email.toUpperCase(), PASSWORD);   // emails are case-insensitive
        assertThat(login.status()).isEqualTo(200);
        assertThat(login.json()).containsEntry("email", email).containsEntry("role", "USER")
                .doesNotContainKey("passwordHash");
        assertThat(login.headers().allValues("set-cookie"))
                .anyMatch(cookie -> cookie.startsWith("TVSESSION=") && cookie.contains("HttpOnly"));

        assertThat(api.get("/api/auth/me").json()).containsEntry("email", email);

        Map<String, String> cookiesBeforeLogout = api.cookies();
        assertThat(api.logout().status()).isEqualTo(204);
        assertThat(api.get("/api/auth/me").status()).isEqualTo(401);

        // The old session cookie is dead on the server, not just forgotten by the browser.
        ApiClient replay = client();
        replay.replaceCookies(cookiesBeforeLogout);
        assertThat(replay.get("/api/auth/me").status()).isEqualTo(401);
    }

    @Test
    void duplicateEmailIsRejected() {
        ApiClient api = client();
        String email = uniqueEmail("dup");
        assertThat(api.register("One", email, PASSWORD).status()).isEqualTo(201);
        assertThat(api.register("Two", email.toUpperCase(), PASSWORD).status()).isEqualTo(409);
    }

    @Test
    void registrationCannotChooseARole() {
        ApiClient api = client();
        api.csrf();
        Response response = api.postJson("/api/auth/register",
                Map.of("name", "Mallory", "email", uniqueEmail("role"), "password", PASSWORD, "role", "ADMIN"));
        assertThat(response.status()).isEqualTo(400);
    }

    @Test
    void weakPasswordsAreRejected() {
        ApiClient api = client();
        assertThat(api.register("Short", uniqueEmail("weak"), "short").status()).isEqualTo(400);
        String seventyThreeBytes = "x".repeat(73);
        assertThat(api.register("Long", uniqueEmail("long"), seventyThreeBytes).status()).isEqualTo(400);
    }

    @Test
    void wrongPasswordAndUnknownEmailAreIndistinguishable() {
        TestUser user = signUp("probe");
        Response wrongPassword = client().login(user.email(), "Wrong-Password-0000");
        Response unknownEmail = client().login(uniqueEmail("nobody"), "Wrong-Password-0000");
        assertThat(wrongPassword.status()).isEqualTo(401);
        assertThat(unknownEmail.status()).isEqualTo(401);
        assertThat(wrongPassword.json().get("message")).isEqualTo(unknownEmail.json().get("message"));
    }

    @Test
    void plantedSessionIdIsNotAdoptedAndSessionRotatesOnEveryLogin() {
        TestUser user = signUp("fixation");
        ApiClient api = client();
        api.setCookie("TVSESSION", "attacker-chosen-session-id");
        assertThat(api.login(user.email(), PASSWORD).status()).isEqualTo(200);
        String first = api.cookie("TVSESSION");
        assertThat(first).isNotNull().isNotEqualTo("attacker-chosen-session-id");

        assertThat(api.login(user.email(), PASSWORD).status()).isEqualTo(200);
        assertThat(api.cookie("TVSESSION")).isNotNull().isNotEqualTo(first);
    }

    @Test
    void protectedEndpointsRequireASession() {
        ApiClient anonymous = client();
        UUID anyId = UUID.randomUUID();
        assertThat(anonymous.get("/api/documents/owned").status()).isEqualTo(401);
        assertThat(anonymous.get("/api/documents/" + anyId).status()).isEqualTo(401);
        assertThat(anonymous.get("/api/documents/" + anyId + "/view").status()).isEqualTo(401);
        assertThat(anonymous.get("/api/documents/" + anyId + "/download").status()).isEqualTo(401);
        assertThat(anonymous.get("/api/admin/audit").status()).isEqualTo(401);
    }

    @Test
    void stateChangingRequestWithoutCsrfTokenIsRejected() {
        TestUser owner = signUp("csrf");
        UUID documentId = uploadPdf(owner);
        Response forged = owner.api().postJsonWithoutCsrf("/api/documents/" + documentId + "/shares",
                Map.of("recipientEmail", "someone@test.local", "permission", "DOWNLOAD"));
        assertThat(forged.status()).isEqualTo(403);
        assertThat(forged.json()).containsEntry("error", "CSRF_REJECTED");
    }

    @Test
    void sixthFailedLoginIsRateLimitedEvenWithTheRightPassword() {
        TestUser user = signUp("ratelimit");
        ApiClient attacker = client();
        for (int i = 0; i < 5; i++) {
            assertThat(attacker.login(user.email(), "Wrong-Password-" + i + "000").status()).isEqualTo(401);
        }
        assertThat(attacker.login(user.email(), PASSWORD).status()).isEqualTo(429);
    }

    @Test
    void eachSuccessfulLoginWritesExactlyOneLoginEvent() {
        TestUser user = signUp("loginaudit");
        long before = jdbc.queryForObject("SELECT count(*) FROM audit_events WHERE actor_id = ? AND action = 'LOGIN'",
                Long.class, uuid(user.id()));
        assertThat(client().login(user.email(), PASSWORD).status()).isEqualTo(200);
        assertThat(client().login(user.email(), "Wrong-Password-9999").status()).isEqualTo(401);
        long after = jdbc.queryForObject("SELECT count(*) FROM audit_events WHERE actor_id = ? AND action = 'LOGIN'",
                Long.class, uuid(user.id()));
        assertThat(after - before).isEqualTo(1);
    }
}
