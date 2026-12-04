package com.devforge.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.devforge.support.ApiClient;
import com.devforge.support.ApiClient.Response;
import com.devforge.support.IntegrationTest;

class AuthFlowIT extends IntegrationTest {

    private static String register(String email, String password) {
        return ApiClient.json("email", email, "password", password, "displayName", "Ada Lovelace");
    }

    @Test
    void registerThenMeLogoutAndLoginAgain() {
        ApiClient client = newClient();
        client.fetchCsrf();
        String email = uniqueEmail();

        Response registered = client.post("/api/v1/auth/register", register(email.toUpperCase(), PASSWORD));
        assertThat(registered.status()).isEqualTo(201);
        assertThat(registered.body().path("email").asString()).isEqualTo(email);
        assertThat(registered.body().path("displayName").asString()).isEqualTo("Ada Lovelace");
        assertThat(registered.body().path("onboardingCompleted").asBoolean()).isFalse();

        assertThat(client.get("/api/v1/me").status()).isEqualTo(200);

        assertThat(client.post("/api/v1/auth/logout", null).status()).isEqualTo(204);
        Response afterLogout = client.get("/api/v1/me");
        assertThat(afterLogout.status()).isEqualTo(401);
        assertThat(afterLogout.code()).isEqualTo("UNAUTHENTICATED");
        assertThat(afterLogout.header("Content-Type")).contains("application/problem+json");

        client.fetchCsrf();
        Response login = client.post("/api/v1/auth/login", ApiClient.json("email", email, "password", PASSWORD));
        assertThat(login.status()).isEqualTo(200);
        assertThat(login.body().path("email").asString()).isEqualTo(email);

        Response me = client.get("/api/v1/me");
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.body().path("id").asString()).isEqualTo(registered.body().path("id").asString());
    }

    @Test
    void loginRotatesSessionIdAndCsrfToken() {
        ApiClient client = registeredClient();
        String sessionBefore = client.cookie("DEVFORGE_SESSION");
        String csrfBefore = client.cookie("XSRF-TOKEN");
        assertThat(sessionBefore).isNotBlank();

        String email = client.get("/api/v1/me").body().path("email").asString();
        Response login = client.post("/api/v1/auth/login", ApiClient.json("email", email, "password", PASSWORD));

        assertThat(login.status()).isEqualTo(200);
        assertThat(client.cookie("DEVFORGE_SESSION")).isNotBlank().isNotEqualTo(sessionBefore);
        assertThat(client.cookie("XSRF-TOKEN")).isNotBlank().isNotEqualTo(csrfBefore);
        assertThat(client.get("/api/v1/me").status()).isEqualTo(200);
    }

    @Test
    void sessionCookieIsHttpOnlyAndSameSite() {
        ApiClient client = newClient();
        client.fetchCsrf();
        Response response = client.post("/api/v1/auth/register", register(uniqueEmail(), PASSWORD));

        String sessionCookie = response.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith("DEVFORGE_SESSION="))
                .findFirst().orElseThrow();
        assertThat(sessionCookie).containsIgnoringCase("HttpOnly").containsIgnoringCase("SameSite=Lax");
    }

    @Test
    void duplicateEmailIsRejectedCaseInsensitively() {
        String email = uniqueEmail();
        ApiClient first = newClient();
        first.fetchCsrf();
        assertThat(first.post("/api/v1/auth/register", register(email, PASSWORD)).status()).isEqualTo(201);

        ApiClient second = newClient();
        second.fetchCsrf();
        Response duplicate = second.post("/api/v1/auth/register", register(email.toUpperCase(), PASSWORD));
        assertThat(duplicate.status()).isEqualTo(409);
        assertThat(duplicate.code()).isEqualTo("EMAIL_TAKEN");
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameError() {
        ApiClient client = registeredClient();
        String email = client.get("/api/v1/me").body().path("email").asString();

        ApiClient other = newClient();
        other.fetchCsrf();
        Response wrongPassword = other.post("/api/v1/auth/login",
                ApiClient.json("email", email, "password", "not-the-password"));
        Response unknownEmail = other.post("/api/v1/auth/login",
                ApiClient.json("email", uniqueEmail(), "password", PASSWORD));

        assertThat(wrongPassword.status()).isEqualTo(401);
        assertThat(wrongPassword.code()).isEqualTo("BAD_CREDENTIALS");
        assertThat(unknownEmail.status()).isEqualTo(401);
        assertThat(unknownEmail.body().path("detail").asString())
                .isEqualTo(wrongPassword.body().path("detail").asString());
    }

    @Test
    void weakPasswordAndInvalidFieldsAreReportedPerField() {
        ApiClient client = newClient();
        client.fetchCsrf();

        Response weak = client.post("/api/v1/auth/register", register(uniqueEmail(), "password123"));
        assertThat(weak.status()).isEqualTo(400);
        assertThat(weak.code()).isEqualTo("VALIDATION_FAILED");
        assertThat(weak.body().path("errors").get(0).path("field").asString()).isEqualTo("password");

        Response invalid = client.post("/api/v1/auth/register",
                ApiClient.json("email", "not-an-email", "password", PASSWORD, "displayName", ""));
        assertThat(invalid.status()).isEqualTo(400);
        assertThat(invalid.body().path("errors").valueStream().map(e -> e.path("field").asString()))
                .contains("email", "displayName");

        Response malformed = client.post("/api/v1/auth/register", "{not json");
        assertThat(malformed.status()).isEqualTo(400);
        assertThat(malformed.code()).isEqualTo("MALFORMED_REQUEST");
    }

    @Test
    void stateChangingRequestsRequireCsrfToken() {
        ApiClient client = newClient();
        client.fetchCsrf();
        client.withoutCsrfHeader();

        Response response = client.post("/api/v1/auth/register", register(uniqueEmail(), PASSWORD));
        assertThat(response.status()).isEqualTo(403);
        assertThat(response.code()).isEqualTo("CSRF_INVALID");
    }

    @Test
    void loginIsRateLimitedPerEmail() {
        ApiClient client = newClient();
        client.fetchCsrf();
        String body = ApiClient.json("email", uniqueEmail(), "password", "wrong-password-1");

        // application-test.yml allows 3 attempts per email per minute.
        for (int i = 0; i < 3; i++) {
            assertThat(client.post("/api/v1/auth/login", body).status()).isEqualTo(401);
        }
        Response limited = client.post("/api/v1/auth/login", body);
        assertThat(limited.status()).isEqualTo(429);
        assertThat(limited.code()).isEqualTo("RATE_LIMITED");
        assertThat(Integer.parseInt(limited.header("Retry-After"))).isPositive();
    }

    @Test
    void responsesCarrySecurityHeadersAndRequestId() {
        Response response = newClient().get("/api/v1/me");

        assertThat(response.header("Content-Security-Policy")).contains("default-src 'self'")
                .contains("frame-ancestors 'none'");
        assertThat(response.header("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.header("X-Frame-Options")).isEqualTo("DENY");
        assertThat(response.header("X-Request-Id")).isNotBlank();
    }
}
