package com.kidstory.backend;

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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Yönetim panelinde ebeveyn hesabı üzerindeki destek işlemleri ve yönetici rol/parola yönetimi. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(EmbeddedPostgresConfig.class)
@ActiveProfiles("test")
class AdminParentActionsTests {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void adminVerifiesEmailAndSendsLinks() throws Exception {
        long id = registerParent();
        MockHttpSession s = superAdmin();
        mvc.perform(get("/admin/parents/" + id).session(s)).andExpect(status().isOk())
                .andExpect(content().string(containsString("E-posta doğrulanmamış")))
                .andExpect(content().string(containsString("E-postayı elle doğrula")));

        int tokens = tokens(id, "EMAIL_VERIFICATION");
        mvc.perform(post("/admin/parents/" + id + "/resend-verification").session(s).with(csrf()))
                .andExpect(flash().attributeExists("notice"));
        assertThat(tokens(id, "EMAIL_VERIFICATION")).isEqualTo(tokens + 1);

        mvc.perform(post("/admin/parents/" + id + "/verify-email").session(s).with(csrf()))
                .andExpect(flash().attributeExists("notice"));
        assertThat(jdbc.queryForObject("SELECT is_email_verified FROM parents WHERE id = ?", Boolean.class, id)).isTrue();
        // İkinci kez doğrulama anlamsız: açık uyarı
        mvc.perform(post("/admin/parents/" + id + "/verify-email").session(s).with(csrf()))
                .andExpect(flash().attribute("problem", "E-posta zaten doğrulanmış"));

        mvc.perform(post("/admin/parents/" + id + "/password-reset").session(s).with(csrf()))
                .andExpect(flash().attributeExists("notice"));
        assertThat(tokens(id, "PASSWORD_RESET")).isEqualTo(1);

        mvc.perform(get("/admin/parents/" + id).session(s)).andExpect(status().isOk())
                .andExpect(content().string(containsString("E-posta elle doğrulandı")))
                .andExpect(content().string(containsString("Parola sıfırlama gönderildi")));
    }

    @Test
    void adminRemovesCreditsWithReasonButNeverBelowZero() throws Exception {
        long id = registerParent();
        MockHttpSession s = superAdmin();
        mvc.perform(post("/admin/parents/" + id + "/credits/remove").session(s).with(csrf()).param("amount", "2").param("reason", ""))
                .andExpect(flash().attribute("problem", "Kredi düşmek için gerekçe yazın"));
        mvc.perform(post("/admin/parents/" + id + "/credits/remove").session(s).with(csrf()).param("amount", "9").param("reason", "Deneme"))
                .andExpect(flash().attributeExists("problem"));
        mvc.perform(post("/admin/parents/" + id + "/credits/remove").session(s).with(csrf()).param("amount", "2").param("reason", "Yanlışlıkla eklendi"))
                .andExpect(flash().attributeExists("notice"));
        assertThat(jdbc.queryForObject("SELECT story_credit_balance FROM credit_wallets WHERE parent_id = ?", Integer.class, id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT t.story_credit_amount FROM credit_transactions t JOIN credit_wallets w ON w.id = t.wallet_id
                WHERE w.parent_id = ? AND t.transaction_type = 'ADMIN_ADJUSTMENT'""", Integer.class, id)).isEqualTo(-2);
    }

    @Test
    void adminSignsOutMobileSessions() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        long id = registerParent(email);
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"Parola123!\"}".formatted(email)))
                .andExpect(status().isOk());
        assertThat(openSessions(id)).isPositive();
        mvc.perform(post("/admin/parents/" + id + "/sign-out").session(superAdmin()).with(csrf()))
                .andExpect(flash().attributeExists("notice"));
        assertThat(openSessions(id)).isZero();
    }

    @Test
    void onlySuperAdminDeletesAccountAndOnlyWithTheExactEmail() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        long id = registerParent(email);
        jdbc.update("INSERT INTO child_profiles (parent_id, name, age) VALUES (?, 'Defne', 5)", id);

        MockHttpSession editor = newAdmin("ROLE_ADMIN");
        mvc.perform(get("/admin/parents/" + id).session(editor)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Hesabı kalıcı olarak sil"))));
        mvc.perform(post("/admin/parents/" + id + "/delete").session(editor).with(csrf()).param("confirmEmail", email))
                .andExpect(status().isForbidden());

        MockHttpSession s = superAdmin();
        mvc.perform(post("/admin/parents/" + id + "/delete").session(s).with(csrf()).param("confirmEmail", "baska@example.com"))
                .andExpect(flash().attributeExists("problem"));
        assertThat(parents(id)).isEqualTo(1);

        mvc.perform(post("/admin/parents/" + id + "/delete").session(s).with(csrf()).param("confirmEmail", email.toUpperCase()))
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl()).endsWith("/admin/parents"));
        assertThat(parents(id)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM child_profiles WHERE parent_id = ?", Integer.class, id)).isZero();
        // Denetim kaydı kalır ama e-posta adresi kalmaz
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_audit_logs WHERE action = 'PARENT_DELETED' AND target_id = ?",
                Integer.class, id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_audit_logs WHERE details LIKE ?", Integer.class, "%" + email + "%"))
                .isZero();
    }

    @Test
    void superAdminChangesRoleAndPasswordOfAnotherAdmin() throws Exception {
        String username = "rol" + UUID.randomUUID().toString().substring(0, 8);
        MockHttpSession editor = newAdmin("ROLE_ADMIN", username);
        long editorId = jdbc.queryForObject("SELECT id FROM admins WHERE username = ?", Long.class, username);
        long selfId = jdbc.queryForObject("SELECT id FROM admins WHERE username = 'testadmin'", Long.class);
        MockHttpSession s = superAdmin();

        mvc.perform(post("/admin/admins/" + selfId + "/role").session(s).with(csrf()).param("role", "ROLE_ADMIN"))
                .andExpect(flash().attribute("problem", "Kendi rolünüzü değiştiremezsiniz"));

        mvc.perform(post("/admin/admins/" + editorId + "/role").session(s).with(csrf()).param("role", "ROLE_SUPER_ADMIN"))
                .andExpect(flash().attributeExists("notice"));
        // Açık oturum eski yetkiyle sürmez: yeniden giriş istenir, yeni girişte süper yönetici sayfaları açılır
        mvc.perform(get("/admin").session(editor))
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl()).endsWith("/admin/login?roleChanged"));
        mvc.perform(get("/admin/admins").session(adminSession(username, "Editor123!"))).andExpect(status().isOk());

        mvc.perform(post("/admin/admins/" + editorId + "/password").session(s).with(csrf()).param("password", "kisa"))
                .andExpect(flash().attributeExists("problem"));
        mvc.perform(post("/admin/admins/" + editorId + "/password").session(s).with(csrf()).param("password", "YeniParola123!"))
                .andExpect(flash().attributeExists("notice"));
        adminSession(username, "YeniParola123!");

        // Askıya alınan yöneticinin oturumu da kapanır
        MockHttpSession again = adminSession(username, "YeniParola123!");
        mvc.perform(post("/admin/admins/" + editorId + "/active").session(s).with(csrf()).param("active", "false"))
                .andExpect(flash().attributeExists("notice"));
        mvc.perform(get("/admin").session(again))
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl()).endsWith("/admin/login?suspended"));
    }

    // ---------- yardımcılar ----------

    private MockHttpSession superAdmin() throws Exception {
        return adminSession("testadmin", "TestAdmin123!");
    }

    private MockHttpSession newAdmin(String role) throws Exception {
        return newAdmin(role, "ed" + UUID.randomUUID().toString().substring(0, 8));
    }

    private MockHttpSession newAdmin(String role, String username) throws Exception {
        mvc.perform(post("/admin/admins").session(superAdmin()).with(csrf())
                        .param("username", username).param("email", username + "@example.com")
                        .param("fullName", "Deneme Yönetici").param("password", "Editor123!").param("role", role))
                .andExpect(status().is3xxRedirection());
        return adminSession(username, "Editor123!");
    }

    private MockHttpSession adminSession(String username, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/admin/login").session(session).with(csrf()).param("username", username).param("password", password))
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl()).endsWith("/admin"));
        return session;
    }

    private long registerParent() throws Exception {
        return registerParent(UUID.randomUUID() + "@example.com");
    }

    private long registerParent(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"Parola123!","firstName":"Test","lastName":"Ebeveyn","consent":true}""".formatted(email)))
                .andExpect(status().isCreated());
        return jdbc.queryForObject("SELECT id FROM parents WHERE email = ?", Long.class, email);
    }

    private int tokens(long parentId, String type) {
        return jdbc.queryForObject("SELECT count(*) FROM account_tokens WHERE parent_id = ? AND token_type = ?", Integer.class, parentId, type);
    }

    private int openSessions(long parentId) {
        return jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE parent_id = ? AND revoked_at IS NULL", Integer.class, parentId);
    }

    private int parents(long id) {
        return jdbc.queryForObject("SELECT count(*) FROM parents WHERE id = ?", Integer.class, id);
    }
}
