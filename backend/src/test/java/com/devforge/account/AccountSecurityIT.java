package com.devforge.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.devforge.support.ApiClient;
import com.devforge.support.ApiClient.Response;
import com.devforge.support.IntegrationTest;

class AccountSecurityIT extends IntegrationTest {

    private static final String NEW_PASSWORD = "a-brand-new-passphrase";

    @Autowired
    private JdbcTemplate jdbc;

    private ApiClient login(String email, String password) {
        ApiClient client = newClient();
        client.fetchCsrf();
        Response response = client.post("/api/v1/auth/login", ApiClient.json("email", email, "password", password));
        return response.status() == 200 ? client : null;
    }

    private static String email(ApiClient client) {
        return client.get("/api/v1/me").body().path("email").asString();
    }

    @Test
    void changingThePasswordRequiresTheCurrentOneAndSignsOutOtherSessions() {
        ApiClient laptop = registeredClient();
        String email = email(laptop);
        ApiClient phone = login(email, PASSWORD);
        assertThat(phone).isNotNull();

        Response wrongCurrent = laptop.put("/api/v1/me/password",
                ApiClient.json("currentPassword", "not-my-password", "newPassword", NEW_PASSWORD));
        assertThat(wrongCurrent.status()).isEqualTo(400);
        assertThat(wrongCurrent.body().path("errors").get(0).path("field").asString()).isEqualTo("currentPassword");

        Response weakNew = laptop.put("/api/v1/me/password",
                ApiClient.json("currentPassword", PASSWORD, "newPassword", "short"));
        assertThat(weakNew.status()).isEqualTo(400);
        assertThat(weakNew.body().path("errors").get(0).path("field").asString()).isEqualTo("newPassword");

        Response changed = laptop.put("/api/v1/me/password",
                ApiClient.json("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD));
        assertThat(changed.status()).isEqualTo(204);

        assertThat(laptop.get("/api/v1/me").status()).as("current session survives").isEqualTo(200);
        assertThat(phone.get("/api/v1/me").status()).as("other session is revoked").isEqualTo(401);
        assertThat(login(email, PASSWORD)).as("old password").isNull();
        assertThat(login(email, NEW_PASSWORD)).as("new password").isNotNull();
    }

    @Test
    void deletingTheAccountRemovesAllDataAndSessions() {
        ApiClient laptop = registeredClient();
        String email = email(laptop);
        ApiClient phone = login(email, PASSWORD);
        laptop.put("/api/v1/profile", ApiClient.json(
                "experienceLevel", "ADVANCED", "interests", List.of("BACKEND"), "learningObjectives", List.of(),
                "orientations", List.of(), "technologies", List.of(
                        java.util.Map.of("name", "Java", "category", "LANGUAGE", "relation", "KNOWN"))));
        String userId = laptop.get("/api/v1/me").body().path("id").asString();

        Response wrongPassword = laptop.delete("/api/v1/me", ApiClient.json("password", "not-my-password"));
        assertThat(wrongPassword.status()).isEqualTo(400);
        assertThat(laptop.get("/api/v1/me").status()).isEqualTo(200);

        Response deleted = laptop.delete("/api/v1/me", ApiClient.json("password", PASSWORD));
        assertThat(deleted.status()).isEqualTo(204);

        assertThat(laptop.get("/api/v1/me").status()).isEqualTo(401);
        assertThat(phone.get("/api/v1/me").status()).isEqualTo(401);
        assertThat(login(email, PASSWORD)).isNull();
        for (String table : List.of("users where id", "user_settings where user_id",
                "developer_profiles where user_id", "profile_interests where user_id",
                "profile_technologies where user_id")) {
            Integer rows = jdbc.queryForObject("select count(*) from " + table + " = ?::uuid", Integer.class, userId);
            assertThat(rows).as(table).isZero();
        }
        Integer sessions = jdbc.queryForObject(
                "select count(*) from spring_session where principal_name = ?", Integer.class, email);
        assertThat(sessions).isZero();
    }

    @Test
    void accountEndpointsRequireCsrfAndAuthentication() {
        ApiClient anonymous = newClient();
        anonymous.fetchCsrf();
        assertThat(anonymous.delete("/api/v1/me", ApiClient.json("password", PASSWORD)).status()).isEqualTo(401);

        ApiClient noCsrf = registeredClient().withoutCsrfHeader();
        assertThat(noCsrf.delete("/api/v1/me", ApiClient.json("password", PASSWORD)).code())
                .isEqualTo("CSRF_INVALID");
    }
}
