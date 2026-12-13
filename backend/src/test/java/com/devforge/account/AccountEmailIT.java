package com.devforge.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.devforge.common.mail.EmailSender.EmailMessage;
import com.devforge.support.ApiClient;
import com.devforge.support.ApiClient.Response;
import com.devforge.support.CapturingEmailSender;
import com.devforge.support.IntegrationTest;

class AccountEmailIT extends IntegrationTest {

    private static final String NEW_PASSWORD = "a-brand-new-passphrase";

    @Autowired
    private CapturingEmailSender mail;

    private static String email(ApiClient client) {
        return client.get("/api/v1/me").body().path("email").asString();
    }

    private static ApiClient anonymous(ApiClient client) {
        client.fetchCsrf();
        return client;
    }

    @Test
    void registrationSendsAVerificationLinkThatVerifiesTheAddressOnce() {
        ApiClient client = registeredClient();
        String address = email(client);
        assertThat(client.get("/api/v1/me").body().path("emailVerified").asBoolean()).isFalse();

        EmailMessage message = mail.awaitEmail(address, 1);
        assertThat(message.subject()).contains("Confirm");
        assertThat(message.text()).contains("/verify-email?token=");
        String token = CapturingEmailSender.token(message);

        // Works without a session (the link may be opened in another browser).
        ApiClient other = anonymous(newClient());
        assertThat(other.post("/api/v1/auth/verify-email", ApiClient.json("token", token)).status()).isEqualTo(204);
        assertThat(client.get("/api/v1/me").body().path("emailVerified").asBoolean()).isTrue();

        Response reused = other.post("/api/v1/auth/verify-email", ApiClient.json("token", token));
        assertThat(reused.status()).isEqualTo(400);
        assertThat(reused.code()).isEqualTo("TOKEN_INVALID");
    }

    @Test
    void resendingReplacesTheEarlierLinkAndStopsOnceVerified() {
        ApiClient client = registeredClient();
        String address = email(client);
        String first = CapturingEmailSender.token(mail.awaitEmail(address, 1));

        assertThat(client.post("/api/v1/me/verification-email", null).status()).isEqualTo(202);
        String second = CapturingEmailSender.token(mail.awaitEmail(address, 2));
        assertThat(second).isNotEqualTo(first);

        ApiClient other = anonymous(newClient());
        assertThat(other.post("/api/v1/auth/verify-email", ApiClient.json("token", first)).code())
                .isEqualTo("TOKEN_INVALID");
        assertThat(other.post("/api/v1/auth/verify-email", ApiClient.json("token", second)).status())
                .isEqualTo(204);

        assertThat(client.post("/api/v1/me/verification-email", null).status()).isEqualTo(202);
        assertThat(mail.sentTo(address)).hasSize(2);
    }

    @Test
    void resendRequiresSignInAndIsRateLimited() {
        ApiClient anonymous = anonymous(newClient());
        assertThat(anonymous.post("/api/v1/me/verification-email", null).status()).isEqualTo(401);

        ApiClient client = registeredClient();
        for (int i = 0; i < 3; i++) {
            assertThat(client.post("/api/v1/me/verification-email", null).status()).isEqualTo(202);
        }
        Response limited = client.post("/api/v1/me/verification-email", null);
        assertThat(limited.status()).isEqualTo(429);
        assertThat(limited.header("Retry-After")).isNotBlank();
    }

    @Test
    void passwordResetChangesThePasswordSignsOutEverySessionAndVerifiesTheAddress() {
        ApiClient client = registeredClient();
        String address = email(client);
        mail.awaitEmail(address, 1);

        ApiClient requester = anonymous(newClient());
        assertThat(requester.post("/api/v1/auth/password-reset", ApiClient.json("email", address.toUpperCase()))
                .status()).isEqualTo(202);
        EmailMessage message = mail.awaitEmail(address, 2);
        assertThat(message.subject()).contains("Reset");
        String token = CapturingEmailSender.token(message);

        Response weak = requester.post("/api/v1/auth/password-reset/confirm",
                ApiClient.json("token", token, "newPassword", "password123"));
        assertThat(weak.status()).isEqualTo(400);
        assertThat(weak.body().path("errors").get(0).path("field").asString()).isEqualTo("newPassword");

        assertThat(requester.post("/api/v1/auth/password-reset/confirm",
                ApiClient.json("token", token, "newPassword", NEW_PASSWORD)).status()).isEqualTo(204);

        // The session that existed before the reset is gone.
        assertThat(client.get("/api/v1/me").status()).isEqualTo(401);

        ApiClient login = anonymous(newClient());
        assertThat(login.post("/api/v1/auth/login", ApiClient.json("email", address, "password", PASSWORD))
                .status()).isEqualTo(401);
        Response signedIn = login.post("/api/v1/auth/login",
                ApiClient.json("email", address, "password", NEW_PASSWORD));
        assertThat(signedIn.status()).isEqualTo(200);
        assertThat(signedIn.body().path("emailVerified").asBoolean()).isTrue();

        Response reused = requester.post("/api/v1/auth/password-reset/confirm",
                ApiClient.json("token", token, "newPassword", "yet-another-passphrase"));
        assertThat(reused.status()).isEqualTo(400);
        assertThat(reused.code()).isEqualTo("TOKEN_INVALID");
    }

    @Test
    void resetRequestLooksTheSameForUnknownAddressesAndSendsNothing() {
        String unknown = uniqueEmail();
        ApiClient requester = anonymous(newClient());

        Response response = requester.post("/api/v1/auth/password-reset", ApiClient.json("email", unknown));
        assertThat(response.status()).isEqualTo(202);
        assertThat(response.rawBody()).isNullOrEmpty();
        assertThat(mail.sentTo(unknown)).isEmpty();
    }

    @Test
    void resetRequestsAreLimitedPerAddress() {
        String address = uniqueEmail();
        ApiClient requester = anonymous(newClient());
        for (int i = 0; i < 3; i++) {
            assertThat(requester.post("/api/v1/auth/password-reset", ApiClient.json("email", address)).status())
                    .isEqualTo(202);
        }
        assertThat(requester.post("/api/v1/auth/password-reset", ApiClient.json("email", address)).status())
                .isEqualTo(429);
    }

    @Test
    void verificationTokensCannotResetPasswordsAndGarbageIsRejected() {
        ApiClient client = registeredClient();
        String verifyToken = CapturingEmailSender.token(mail.awaitEmail(email(client), 1));

        ApiClient other = anonymous(newClient());
        assertThat(other.post("/api/v1/auth/password-reset/confirm",
                ApiClient.json("token", verifyToken, "newPassword", NEW_PASSWORD)).code()).isEqualTo("TOKEN_INVALID");
        assertThat(other.post("/api/v1/auth/verify-email", ApiClient.json("token", "not-a-real-token")).code())
                .isEqualTo("TOKEN_INVALID");
        assertThat(other.post("/api/v1/auth/verify-email", ApiClient.json("token", "")).code())
                .isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void emailEndpointsRequireCsrf() {
        ApiClient client = anonymous(newClient()).withoutCsrfHeader();
        assertThat(client.post("/api/v1/auth/password-reset", ApiClient.json("email", uniqueEmail())).code())
                .isEqualTo("CSRF_INVALID");
    }
}
