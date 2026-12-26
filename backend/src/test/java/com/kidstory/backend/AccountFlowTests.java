package com.kidstory.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Adım 3: e-posta doğrulama, parola sıfırlama, yenileme token'ı ve giriş kilidi. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({EmbeddedPostgresConfig.class, RecordingEmailSender.Config.class})
@ActiveProfiles("test")
class AccountFlowTests {

    private static final String PASSWORD = "Parola123!";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired RecordingEmailSender mail;

    @Test
    void googleButtonExplainsItIsNotOpenWithoutKeys() throws Exception {
        mvc.perform(get("/login")).andExpect(content().string(org.hamcrest.Matchers.containsString("Google ile giriş yap")));
        mvc.perform(get("/register")).andExpect(content().string(org.hamcrest.Matchers.containsString("Google ile devam et")));
        mvc.perform(post("/api/v1/auth/google/start")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("henüz açılmadı")));
        mvc.perform(get("/auth/google")).andExpect(redirectedUrl("/login?google=yakinda"));
        mvc.perform(get("/login").param("google", "yakinda"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("henüz açılmadı")));
    }

    @Test
    void registrationSendsVerificationLinkThatVerifiesOnce() throws Exception {
        String email = email();
        register(email);
        assertThat(verified(email)).isFalse();

        String token = mail.lastToken(email, "/verify-email");
        mvc.perform(get("/verify-email").param("token", token))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("doğrulandı")));
        assertThat(verified(email)).isTrue();

        mvc.perform(get("/verify-email").param("token", token))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Bağlantı geçersiz")));
    }

    @Test
    void resendInvalidatesPreviousVerificationLink() throws Exception {
        String email = email();
        String access = JsonPath.read(register(email).andReturn().getResponse().getContentAsString(), "$.accessToken");
        String first = mail.lastToken(email, "/verify-email");

        // Kayıtta gönderildi: 3 dakika dolmadan yenisi istenemez, kalan süre söylenir
        resend(access).andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("dakika")));
        ageVerificationMails(email, "4 minutes");
        resend(access).andExpect(status().isAccepted());
        String second = mail.lastToken(email, "/verify-email");

        verifyApi(first).andExpect(status().isBadRequest());
        verifyApi(second).andExpect(status().isNoContent());
    }

    @Test
    void verificationMailsAreLimitedPerDay() throws Exception {
        String email = email();
        String access = JsonPath.read(register(email).andReturn().getResponse().getContentAsString(), "$.accessToken");
        for (int i = 0; i < 4; i++) {
            ageVerificationMails(email, "4 minutes");
            resend(access).andExpect(status().isAccepted());
        }
        ageVerificationMails(email, "4 minutes");
        resend(access).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("en fazla 5")));
        assertThat(mail.to(email)).hasSize(5);
        ageVerificationMails(email, "25 hours");
        resend(access).andExpect(status().isAccepted());
    }

    private ResultActions resend(String access) throws Exception {
        return mvc.perform(post("/api/v1/account/verify-email/resend").header("Authorization", "Bearer " + access));
    }

    private void ageVerificationMails(String email, String by) {
        jdbc.update("UPDATE account_tokens SET created_at = created_at - ?::interval WHERE token_type = 'EMAIL_VERIFICATION'"
                + " AND parent_id = (SELECT id FROM parents WHERE email = ?)", by, email);
    }

    /** Parola sıfırlanınca web oturumu ve süresi dolmamış erişim belirteci de düşer. */
    @Test
    void passwordResetEndsWebSessionAndAccessToken() throws Exception {
        String email = email();
        String access = JsonPath.read(register(email).andReturn().getResponse().getContentAsString(), "$.accessToken");
        MockHttpSession web = new MockHttpSession();
        mvc.perform(post("/login").session(web).with(csrf()).param("username", email).param("password", PASSWORD));
        mvc.perform(get("/app/children").session(web)).andExpect(status().isOk());

        mvc.perform(post("/forgot-password").with(csrf()).param("email", email));
        mvc.perform(post("/reset-password").with(csrf()).param("token", mail.lastToken(email, "/reset-password"))
                .param("newPassword", "YeniParola456!")).andExpect(redirectedUrl("/login?reset"));

        mvc.perform(get("/app/children").session(web)).andExpect(redirectedUrl("/login?sessionEnded"));
        mvc.perform(get("/api/v1/account").header("Authorization", "Bearer " + access)).andExpect(status().isUnauthorized());
        String fresh = JsonPath.read(login(email, "YeniParola456!").andReturn().getResponse().getContentAsString(), "$.accessToken");
        mvc.perform(get("/api/v1/account").header("Authorization", "Bearer " + fresh)).andExpect(status().isOk());
    }

    /** Kilitlenen hesabın sahibine haber verilir; e-postadaki bağlantıyla sıfırlama kilidi kaldırır. */
    @Test
    void lockedAccountOwnerGetsMailWhoseResetLinkUnlocks() throws Exception {
        String email = email();
        register(email);
        for (int i = 0; i < 5; i++) {
            login(email, "yanlis").andExpect(status().isUnauthorized());
        }
        login(email, PASSWORD).andExpect(status().isTooManyRequests());
        assertThat(mail.to(email).getLast().subject()).contains("kilitlendi");
        mvc.perform(post("/reset-password").with(csrf()).param("token", mail.lastToken(email, "/reset-password"))
                .param("newPassword", "YeniParola456!")).andExpect(redirectedUrl("/login?reset"));
        login(email, "YeniParola456!").andExpect(status().isOk());
    }

    /** Açık oturumda parola deneyerek hesabı ele geçirmek de 5 hatada kilitlenir. */
    @Test
    void passwordConfirmationIsLockedAfterRepeatedFailures() throws Exception {
        String email = email();
        String access = JsonPath.read(register(email).andReturn().getResponse().getContentAsString(), "$.accessToken");
        for (int i = 0; i < 5; i++) {
            deleteAccount(access, "yanlis").andExpect(jsonPath("$.errors.password").value("Parola yanlış"));
        }
        deleteAccount(access, PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value(org.hamcrest.Matchers.containsString("15 dakika")));
        login(email, PASSWORD).andExpect(status().isOk());
        assertThat(mail.to(email).getLast().subject()).contains("kilitlendi");
    }

    private ResultActions deleteAccount(String access, String password) throws Exception {
        return mvc.perform(post("/api/v1/account/delete").header("Authorization", "Bearer " + access)
                .contentType(MediaType.APPLICATION_JSON).content("{\"confirmWord\":\"SİL\",\"password\":\"%s\"}".formatted(password)));
    }

    @Test
    void tooLongEmailAndPasswordAreRejectedWithClearMessage() throws Exception {
        String body = """
                {"email":"%s","password":"%s","firstName":"A","lastName":"B","consent":true}""";
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body.formatted(email(), "ğüşiöç".repeat(8)))) // 48 karakter, 88 bayt
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").value(org.hamcrest.Matchers.containsString("Türkçe harfler")));
        String label = "a".repeat(60) + ".";
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body.formatted("a@" + label.repeat(5) + "com", PASSWORD)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    void passwordResetChangesPasswordAndEndsMobileSessions() throws Exception {
        String email = email();
        String refresh = JsonPath.read(register(email).andReturn().getResponse().getContentAsString(), "$.refreshToken");

        mvc.perform(post("/api/v1/auth/password/forgot").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\"}".formatted(email))).andExpect(status().isAccepted());
        String token = mail.lastToken(email, "/reset-password");

        mvc.perform(post("/api/v1/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"newPassword\":\"YeniParola456!\"}".formatted(token)))
                .andExpect(status().isNoContent());

        login(email, PASSWORD).andExpect(status().isUnauthorized());
        login(email, "YeniParola456!").andExpect(status().isOk());
        refresh(refresh).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"newPassword\":\"BaskaParola789!\"}".formatted(token)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void forgotPasswordGivesSameAnswerForUnknownEmail() throws Exception {
        String unknown = email();
        mvc.perform(post("/api/v1/auth/password/forgot").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\"}".formatted(unknown))).andExpect(status().isAccepted());
        assertThat(mail.to(unknown)).isEmpty();
    }

    @Test
    void webPasswordResetFlow() throws Exception {
        String email = email();
        register(email);
        mvc.perform(post("/forgot-password").with(csrf()).param("email", email))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("bağlantısı gönderildi")));
        String token = mail.lastToken(email, "/reset-password");

        mvc.perform(get("/reset-password").param("token", token))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Parolayı değiştir")));
        mvc.perform(post("/reset-password").with(csrf()).param("token", token).param("newPassword", "WebParola123!"))
                .andExpect(redirectedUrl("/login?reset"));
        mvc.perform(post("/login").with(csrf()).param("username", email).param("password", "WebParola123!"))
                .andExpect(redirectedUrl("/app/children"));
    }

    @Test
    void refreshTokenRotatesAndReuseEndsOnlyThatDevice() throws Exception {
        String email = email();
        String first = JsonPath.read(register(email).andReturn().getResponse().getContentAsString(), "$.refreshToken");

        String body = refresh(first).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String second = JsonPath.read(body, "$.refreshToken");
        assertThat(second).isNotEqualTo(first);
        String otherDevice = JsonPath.read(login(email, PASSWORD).andReturn().getResponse().getContentAsString(), "$.refreshToken");
        assertThat((String) JsonPath.read(body, "$.accessToken")).isNotBlank();

        refresh(first).andExpect(status().isBadRequest());
        refresh(second).andExpect(status().isBadRequest());
        refresh(otherDevice).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE token_hash IS NOT NULL AND revoked_at IS NULL"
                + " AND parent_id = (SELECT id FROM parents WHERE email = ?)", Integer.class, email)).isEqualTo(1);
    }

    @Test
    void logoutRevokesRefreshToken() throws Exception {
        String refresh = JsonPath.read(register(email()).andReturn().getResponse().getContentAsString(), "$.refreshToken");
        mvc.perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"%s\"}".formatted(refresh))).andExpect(status().isNoContent());
        refresh(refresh).andExpect(status().isBadRequest());
    }

    @Test
    void tokensAreStoredOnlyAsHashes() throws Exception {
        String email = email();
        String refresh = JsonPath.read(register(email).andReturn().getResponse().getContentAsString(), "$.refreshToken");
        String verify = mail.lastToken(email, "/verify-email");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE token_hash = ?", Integer.class, refresh)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account_tokens WHERE token_hash = ?", Integer.class, verify)).isZero();
    }

    @Test
    void repeatedWrongPasswordsLockTheAccountForApiAndWeb() throws Exception {
        String email = email();
        register(email);
        for (int i = 0; i < 5; i++) {
            login(email, "yanlis-parola").andExpect(status().isUnauthorized());
        }
        login(email, PASSWORD).andExpect(status().isTooManyRequests());
        mvc.perform(post("/login").with(csrf()).param("username", email).param("password", PASSWORD))
                .andExpect(redirectedUrl("/login?locked"));
    }

    @Test
    void parentCanEditChildOnWeb() throws Exception {
        String email = email();
        register(email);
        var session = new org.springframework.mock.web.MockHttpSession();
        mvc.perform(post("/login").session(session).with(csrf()).param("username", email).param("password", PASSWORD));
        mvc.perform(post("/app/children").session(session).with(csrf()).param("name", "Deniz").param("age", "4"))
                .andExpect(redirectedUrl("/app/children"));
        Long id = jdbc.queryForObject("SELECT c.id FROM child_profiles c JOIN parents p ON p.id = c.parent_id WHERE p.email = ?",
                Long.class, email);

        mvc.perform(get("/app/children/" + id + "/edit").session(session))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Deniz")));
        mvc.perform(post("/app/children/" + id).session(session).with(csrf())
                        .param("name", "Deniz").param("age", "6").param("bedtimeHour", "21:15"))
                .andExpect(redirectedUrl("/app/children"));
        assertThat(jdbc.queryForObject("SELECT age FROM child_profiles WHERE id = ?", Integer.class, id)).isEqualTo(6);
        assertThat(jdbc.queryForObject("SELECT bedtime_hour::text FROM child_profiles WHERE id = ?", String.class, id))
                .isEqualTo("21:15:00");
    }

    /** Ana ekran çocuk listesidir; doğrulanmamış ve çocuğu olmayan yeni ebeveyn boş durumu ve doğrulama uyarısını görür. */
    @Test
    void parentHomeIsChildrenList() throws Exception {
        String email = email();
        register(email);
        var session = new org.springframework.mock.web.MockHttpSession();
        mvc.perform(post("/login").session(session).with(csrf()).param("username", email).param("password", PASSWORD))
                .andExpect(redirectedUrl("/app/children"));
        mvc.perform(get("/").session(session)).andExpect(redirectedUrl("/app/children"));
        mvc.perform(get("/app").session(session)).andExpect(redirectedUrl("/app/children"));
        // Doğrulama parametresi yokken uyarı 500 vermemeli (null-güvenli ifade)
        mvc.perform(get("/app/children").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Henüz çocuk eklemediniz")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("E-posta adresinizi doğrulayın")));
        mvc.perform(get("/app/stories").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Tüm masallar")));
    }

    private Boolean verified(String email) {
        return jdbc.queryForObject("SELECT is_email_verified FROM parents WHERE email = ?", Boolean.class, email);
    }

    private ResultActions register(String email) throws Exception {
        return mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s","firstName":"Ayşe","lastName":"Kaya","consent":true}
                """.formatted(email, PASSWORD))).andExpect(status().isCreated()).andExpect(jsonPath("$.refreshToken").exists());
    }

    private ResultActions login(String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }

    private ResultActions refresh(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"%s\"}".formatted(token)));
    }

    private ResultActions verifyApi(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/verify-email").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"%s\"}".formatted(token)));
    }

    private static String email() {
        return UUID.randomUUID() + "@example.com";
    }
}
