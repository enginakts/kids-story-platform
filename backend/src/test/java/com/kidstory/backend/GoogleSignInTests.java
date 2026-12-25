package com.kidstory.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.Map;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Google ile giriş: web, uygulama, hesap bağlama ve parolasız hesap. Google'ın yerine FakeGoogle yanıt verir. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({EmbeddedPostgresConfig.class, RecordingEmailSender.Config.class})
@ActiveProfiles("test")
class GoogleSignInTests {

    private static final FakeGoogle GOOGLE = new FakeGoogle();
    private static final String PASSWORD = "Parola123!";

    @DynamicPropertySource
    static void google(DynamicPropertyRegistry registry) {
        registry.add("app.google.client-id", () -> FakeGoogle.CLIENT_ID);
        registry.add("app.google.client-secret", () -> FakeGoogle.CLIENT_SECRET);
        registry.add("app.google.auth-url", () -> GOOGLE.url("/auth"));
        registry.add("app.google.token-url", () -> GOOGLE.url("/token"));
        registry.add("app.google.jwks-url", () -> GOOGLE.url("/certs"));
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    private final String subject = UUID.randomUUID().toString();
    private final String email = UUID.randomUUID() + "@gmail.com";
    private final MockHttpSession browser = new MockHttpSession();

    @Test
    void newParentGetsAccountOnlyAfterConsent() throws Exception {
        mvc.perform(get("/login")).andExpect(content().string(containsString("Google ile giriş yap")));
        google(null, Map.of()).andExpect(redirectedUrl("/auth/google/consent"));
        assertThat(accounts()).isZero();
        mvc.perform(get("/auth/google/consent").session(browser)).andExpect(status().isOk())
                .andExpect(content().string(containsString(email))).andExpect(content().string(containsString("Elif")));

        mvc.perform(post("/auth/google/consent").session(browser).with(csrf()).param("firstName", "Elif").param("lastName", "Kaya")
                        .param("_consent", "on")).andExpect(status().isOk()).andExpect(content().string(containsString("ebeveyn onayı gereklidir")));
        assertThat(accounts()).isZero();

        consent().andExpect(redirectedUrl("/app/children"));
        mvc.perform(get("/app/children").session(browser)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("E-posta adresinizi doğrulayın"))));
        assertThat(jdbc.queryForMap("""
                SELECT p.is_email_verified, p.password_set, w.story_credit_balance, (SELECT count(*) FROM parent_consents c WHERE c.parent_id = p.id) AS consents
                FROM parents p JOIN credit_wallets w ON w.parent_id = p.id WHERE p.email = ?""", email))
                .containsEntry("is_email_verified", true).containsEntry("password_set", false)
                .containsEntry("story_credit_balance", 3).containsEntry("consents", 1L);

        // Sonraki giriş doğrudan; Google'daki adres değişse de hesap aynı kalır
        MockHttpSession other = new MockHttpSession();
        String url = start(other, null);
        String code = GOOGLE.approve(url, subject, "yeni-" + email, Map.of());
        mvc.perform(get("/auth/google/callback").session(other).param("state", FakeGoogle.query(url.substring(url.indexOf('?') + 1)).get("state"))
                .param("code", code)).andExpect(redirectedUrl("/app/children"));
        assertThat(accounts()).isEqualTo(1);
    }

    @Test
    void verifiedAccountIsLinkedAndKeepsItsPassword() throws Exception {
        register();
        jdbc.update("UPDATE parents SET is_email_verified = TRUE WHERE email = ?", email);
        google(null, Map.of()).andExpect(redirectedUrl("/app/children"));
        login(PASSWORD).andExpect(status().isOk());

        // Aynı adresle gelen başka bir Google hesabına devredilmez
        MockHttpSession other = new MockHttpSession();
        callback(other, start(other, null), UUID.randomUUID().toString(), Map.of()).andExpect(redirectedUrl("/login?google=parola"));
    }

    @Test
    void unverifiedAccountLosesPasswordAndSessionsOfWhoeverOpenedIt() throws Exception {
        String tokens = register();
        google(null, Map.of()).andExpect(redirectedUrl("/app/children"));
        mvc.perform(get("/app/children").session(browser)).andExpect(status().isOk());

        login(PASSWORD).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/account").header("Authorization", "Bearer " + JsonPath.read(tokens, "$.accessToken")))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + JsonPath.read(tokens, "$.refreshToken") + "\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void refusesSuspendedAndUncertainOwners() throws Exception {
        register();
        // Gmail ya da Workspace dışındaki adresin bugünkü sahibi kesin değil: var olan hesap devredilmez
        String outside = UUID.randomUUID() + "@example.com";
        jdbc.update("UPDATE parents SET email = ? WHERE email = ?", outside, email);
        google(null, Map.of("email", outside)).andExpect(redirectedUrl("/login?google=parola"));
        jdbc.update("UPDATE parents SET email = ?, is_active = FALSE WHERE email = ?", email, outside);
        google(null, Map.of()).andExpect(redirectedUrl("/login?google=askida"));
        mvc.perform(get("/login?google=askida")).andExpect(content().string(containsString("askıya alındı")));
    }

    @Test
    void refusesForgedOrForeignAnswers() throws Exception {
        for (Map<String, Object> bad : java.util.List.<Map<String, Object>>of(Map.of("aud", "baska-uygulama"), Map.of("nonce", "eski"),
                Map.of("iss", "https://kotu.example"), Map.of("email_verified", false))) {
            google(null, bad).andExpect(redirectedUrl("/login?google=hata"));
        }
        String url = start(browser, null);
        String code = GOOGLE.approve(url, subject, email, Map.of());
        mvc.perform(get("/auth/google/callback").session(browser).param("state", "baska").param("code", code))
                .andExpect(redirectedUrl("/login?google=hata"));
        String state = state(start(browser, null));
        mvc.perform(get("/auth/google/callback").session(browser).param("state", state).param("error", "access_denied"))
                .andExpect(redirectedUrl("/login?google=iptal"));
        mvc.perform(get("/auth/google/consent").session(browser)).andExpect(redirectedUrl("/login"));
        assertThat(accounts()).isZero();
    }

    @Test
    void appFinishesWithOneTimeCodeAndItsOwnSecret() throws Exception {
        mvc.perform(get("/api/v1/auth/google")).andExpect(jsonPath("$.enabled").value(true));
        String started = mvc.perform(post("/api/v1/auth/google/start")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String ticket = ((String) JsonPath.read(started, "$.url")).split("app=")[1];
        String secret = JsonPath.read(started, "$.secret");

        google(ticket, Map.of()).andExpect(redirectedUrl("/auth/google/consent"));
        String page = consent().andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String code = page.split("href=\"masaldunyasi://giris\\?code=")[1].split("\"")[0];
        mvc.perform(get("/app/children").session(browser)).andExpect(status().is3xxRedirection()); // tarayıcıda oturum açılmaz

        finish(code, "baska-gizli").andExpect(status().isBadRequest());
        String tokens = finish(code, secret).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        finish(code, secret).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/account").header("Authorization", "Bearer " + JsonPath.read(tokens, "$.accessToken")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email)).andExpect(jsonPath("$.hasPassword").value(false));

        // Kullanılmış bilet yeni bir girişi uygulamaya taşımaz
        google(ticket, Map.of()).andExpect(status().isOk()).andExpect(content().string(containsString("Giriş yapılamadı")));
    }

    @Test
    void accountWithoutPasswordConfirmsWithRecentGoogleSignIn() throws Exception {
        google(null, Map.of());
        consent();
        mvc.perform(get("/app/profile").session(browser)).andExpect(content().string(containsString("Parola belirle")))
                .andExpect(content().string(not(containsString("deletePassword"))));
        jdbc.update("UPDATE parents SET google_confirmed_at = now() - interval '11 minutes' WHERE email = ?", email);
        delete();
        assertThat(accounts()).isEqualTo(1);
        mvc.perform(post("/app/profile/password").session(browser).with(csrf()).param("newPassword", PASSWORD))
                .andExpect(redirectedUrl("/app/profile#parola"));

        google(null, Map.of()).andExpect(redirectedUrl("/app/children"));
        mvc.perform(post("/app/profile/password").session(browser).with(csrf()).param("newPassword", PASSWORD))
                .andExpect(redirectedUrl("/login?reset"));
        login(PASSWORD).andExpect(status().isOk());
        jdbc.update("UPDATE parents SET password_set = FALSE WHERE email = ?", email);
        MockHttpSession again = new MockHttpSession();
        callback(again, start(again, null), subject, Map.of());
        mvc.perform(post("/app/profile/delete").session(again).with(csrf()).param("confirmWord", "SİL")).andExpect(redirectedUrl("/?hesapSilindi"));
        assertThat(accounts()).isZero();
    }

    // ---------- yardımcılar ----------

    private String start(MockHttpSession session, String ticket) throws Exception {
        var request = get("/auth/google").session(session);
        if (ticket != null) {
            request.param("app", ticket);
        }
        return mvc.perform(request).andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
    }

    private static String state(String url) {
        return FakeGoogle.query(url.substring(url.indexOf('?') + 1)).get("state");
    }

    private ResultActions callback(MockHttpSession session, String url, String googleSubject, Map<String, Object> overrides) throws Exception {
        return mvc.perform(get("/auth/google/callback").session(session).param("state", state(url))
                .param("code", GOOGLE.approve(url, googleSubject, email, overrides)));
    }

    private ResultActions google(String ticket, Map<String, Object> overrides) throws Exception {
        return callback(browser, start(browser, ticket), subject, overrides);
    }

    private ResultActions consent() throws Exception {
        return mvc.perform(post("/auth/google/consent").session(browser).with(csrf())
                .param("firstName", "Elif").param("lastName", "Kaya").param("consent", "true"));
    }

    private ResultActions finish(String code, String secret) throws Exception {
        return mvc.perform(post("/api/v1/auth/google/finish").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"%s\",\"secret\":\"%s\"}".formatted(code, secret)));
    }

    private void delete() throws Exception {
        mvc.perform(post("/app/profile/delete").session(browser).with(csrf()).param("confirmWord", "SİL")).andExpect(redirectedUrl("/app/profile#sil"));
    }

    private String register() throws Exception {
        return mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s","firstName":"Ayşe","lastName":"Kaya","consent":true}
                """.formatted(email, PASSWORD))).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private ResultActions login(String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }

    private int accounts() {
        return jdbc.queryForObject("SELECT count(*) FROM parents WHERE email = ? OR google_subject = ?", Integer.class, email, subject);
    }
}
