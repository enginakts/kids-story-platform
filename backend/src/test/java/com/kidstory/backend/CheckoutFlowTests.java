package com.kidstory.backend;

import com.jayway.jsonpath.JsonPath;
import com.kidstory.backend.service.PaymentOrderService;
import com.kidstory.backend.service.PaymentOrderService.VerifiedPayment;
import com.kidstory.backend.service.payment.CheckoutService;
import com.kidstory.backend.service.payment.PaymentGateway.Result;
import com.kidstory.backend.service.payment.PaymentGateway.State;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Kartla kredi satın alma: paket sayfası, ödeme dönüşü, bildirim ve bekleyen siparişlerin yoklanması. */
@SpringBootTest(properties = {"app.payments.mobile-web-checkout=true", "app.security.ip-requests-per-minute=1000"})
@AutoConfigureMockMvc
@Import({EmbeddedPostgresConfig.class, RecordingEmailSender.Config.class, ScriptedPaymentGateway.Config.class})
@ActiveProfiles("test")
class CheckoutFlowTests {

    private static final String PASSWORD = "Parola123!";
    private static final int GIFT = 3;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ScriptedPaymentGateway gateway;
    @Autowired CheckoutService checkout;
    @Autowired PaymentOrderService orders;

    private long parentId;
    private String jwt;
    private MockHttpSession session;

    @BeforeEach
    void setUp() throws Exception {
        gateway.reset();
        jdbc.update("UPDATE credit_packages SET is_active = code IN ('STARTER', 'ECONOMY', 'ADVANCED')");
        String email = UUID.randomUUID() + "@example.com";
        jwt = JsonPath.read(mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s","firstName":"Ayşe","lastName":"Kaya","consent":true}
                """.formatted(email, PASSWORD))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8), "$.accessToken");
        parentId = jdbc.queryForObject("SELECT id FROM parents WHERE email = ?", Long.class, email);
        jdbc.update("UPDATE parents SET is_email_verified = TRUE WHERE id = ?", parentId);
        jdbc.update("INSERT INTO billing_contacts (parent_id, phone, city, address) VALUES (?, '+905551234567', 'İzmir', 'Çiçek Mah. No:3')", parentId);
        session = (MockHttpSession) mvc.perform(post("/login").with(csrf()).param("username", email).param("password", PASSWORD))
                .andReturn().getRequest().getSession();
    }

    @AfterEach
    void closeSales() {
        jdbc.update("UPDATE credit_packages SET is_active = FALSE");
    }

    @Test
    void webPurchaseCreditsOnceWhenParentReturns() throws Exception {
        String token = buyOnWeb("ECONOMY");
        // Sağlayıcıya giden sipariş: fiyat paketten, telefon ve adres profilden
        var sent = gateway.opened.getFirst();
        assertThat(sent.amountKurus()).isEqualTo(25500);
        assertThat(sent.buyer().contact().phone()).isEqualTo("0555 123 45 67");
        assertThat(sent.callbackUrl()).endsWith("/payments/iyzico/callback");

        gateway.pay(token, "P-" + token);
        String no = orderNo(token);
        // Dönüş isteği çerezsiz ve CSRF'siz gelir; oturum çerezi yazılırsa ebeveyn hesabından çıkmış olur
        back(token, false).andExpect(redirectedUrl("/payments/" + no)).andExpect(cookie().doesNotExist("JSESSIONID"));
        back(token, false).andExpect(status().isSeeOther());
        assertThat(balance()).isEqualTo(GIFT + 30);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM credit_transactions t JOIN payment_orders o ON o.id = t.order_id WHERE o.order_no = ?",
                Integer.class, no)).isEqualTo(1);

        mvc.perform(get("/payments/" + no)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Ödeme alındı")))
                .andExpect(content().string(containsString("+30 masal kredisi")))
                .andExpect(content().string(not(containsString("Ayşe"))));
        mvc.perform(get("/app/credits").session(session)).andExpect(content().string(containsString(no)))
                .andExpect(content().string(containsString("gününe kadar geçerli"))).andExpect(content().string(containsString("6 ay geçerli")));
        api(get("/api/v1/account")).andExpect(jsonPath("$.planUntil").isNotEmpty()).andExpect(jsonPath("$.planNotice").isEmpty())
                .andExpect(jsonPath("$.discoverAds").value(true));
    }

    @Test
    void onlyTheAdvancedPackageRemovesDiscoverAds() throws Exception {
        api(get("/api/v1/account")).andExpect(jsonPath("$.planUntil").isEmpty());
        String token = buyOnWeb("ADVANCED");
        gateway.pay(token, "P-" + token);
        back(token, false);
        api(get("/api/v1/account")).andExpect(jsonPath("$.discoverAds").value(false));
        jdbc.update("UPDATE payment_orders SET valid_until = now() + interval '2 days' WHERE parent_id = ?", parentId);
        mvc.perform(get("/app/children").session(session)).andExpect(content().string(containsString("plan krediniz silinir")));
    }

    @Test
    void packagePageShowsCalculatedPricesAndHidesUnapprovedListPrice() throws Exception {
        mvc.perform(get("/app/credits").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Masal başına 9,90 TL<")))
                .andExpect(content().string(containsString("Masal başına 8,50 TL · 45 TL tasarruf")))
                .andExpect(content().string(containsString("Masal başına 8 TL · 100 TL tasarruf")))
                .andExpect(content().string(containsString("En Avantajlı")))
                .andExpect(content().string(not(containsString("300 TL"))));
    }

    @Test
    void salesAreClosedWithoutKeysOrActivePackages() throws Exception {
        gateway.available = false;
        mvc.perform(get("/app/credits").session(session)).andExpect(content().string(containsString("Satış yakında")))
                .andExpect(content().string(containsString("255 TL"))).andExpect(content().string(containsString("Yakında</button>")))
                .andExpect(content().string(not(containsString("Satın al<"))));
        mvc.perform(post("/app/credits").session(session).with(csrf()).param("packageCode", "STARTER"))
                .andExpect(flash().attributeExists("problem"));

        gateway.available = true;
        jdbc.update("UPDATE credit_packages SET is_active = FALSE WHERE code = 'ADVANCED'");
        mvc.perform(post("/app/credits").session(session).with(csrf()).param("packageCode", "ADVANCED"))
                .andExpect(redirectedUrl("/app/credits"));
        assertThat(orderCount()).isZero();
    }

    @Test
    void plannedPackagesAreShownButCannotBeBoughtBeforeSalesOpen() throws Exception {
        gateway.available = false;
        jdbc.update("UPDATE credit_packages SET is_active = FALSE");
        mvc.perform(get("/app/credits").session(session)).andExpect(content().string(containsString("Başlangıç Paketi")))
                .andExpect(content().string(containsString("Gelişmiş Paket"))).andExpect(content().string(not(containsString("Orta paket"))))
                .andExpect(content().string(not(containsString("name=\"packageCode\""))));
        api(get("/api/v1/payments/packages")).andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.packages", hasSize(3))).andExpect(jsonPath("$.packages[0].price").value("99 TL"))
                .andExpect(jsonPath("$.packages[*].validityMonths", org.hamcrest.Matchers.contains(3, 6, 12)))
                .andExpect(jsonPath("$.packages[*].adFree", org.hamcrest.Matchers.contains(false, false, true)));
        api(get("/api/v1/account")).andExpect(jsonPath("$.purchasesAvailable").value(false)).andExpect(jsonPath("$.packagesVisible").value(true));
        api(post("/api/v1/payments/orders").contentType(MediaType.APPLICATION_JSON).content("{\"packageCode\":\"STARTER\"}"))
                .andExpect(status().isConflict());
        // Ödeme anahtarı girilse de kapalı paket satışa açılmış sayılmaz
        gateway.available = true;
        api(get("/api/v1/payments/packages")).andExpect(jsonPath("$.available").value(false));
        api(post("/api/v1/payments/orders").contentType(MediaType.APPLICATION_JSON).content("{\"packageCode\":\"STARTER\"}"))
                .andExpect(status().isConflict());
        assertThat(orderCount()).isZero();
    }

    @Test
    void buyingNeedsVerifiedEmailAndContact() throws Exception {
        jdbc.update("UPDATE parents SET is_email_verified = FALSE WHERE id = ?", parentId);
        api(post("/api/v1/payments/orders").contentType(MediaType.APPLICATION_JSON).content("{\"packageCode\":\"STARTER\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail", containsString("e-posta")));
        jdbc.update("UPDATE parents SET is_email_verified = TRUE WHERE id = ?", parentId);
        jdbc.update("DELETE FROM billing_contacts WHERE parent_id = ?", parentId);
        api(post("/api/v1/payments/orders").contentType(MediaType.APPLICATION_JSON).content("{\"packageCode\":\"STARTER\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail", containsString("telefon ve adres")));
        mvc.perform(get("/app/credits").session(session)).andExpect(content().string(containsString("telefon ve adresinizi ekleyin")));
        assertThat(orderCount()).isZero();
    }

    @Test
    void mobilePurchaseIgnoresClientPriceAndStaysPrivate() throws Exception {
        api(get("/api/v1/account")).andExpect(jsonPath("$.purchasesAvailable").value(true));
        api(get("/api/v1/payments/packages")).andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.packages", hasSize(3)))
                .andExpect(jsonPath("$.packages[1].price").value("255 TL"))
                .andExpect(jsonPath("$.packages[1].savings").value("45 TL"))
                .andExpect(jsonPath("$.packages[1].listPrice").isEmpty());

        String body = api(post("/api/v1/payments/orders").contentType(MediaType.APPLICATION_JSON)
                .content("{\"packageCode\":\"STARTER\",\"price\":1,\"amountKurus\":1}")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String no = JsonPath.read(body, "$.orderNo");
        assertThat(gateway.opened.getFirst().amountKurus()).isEqualTo(9900);

        String token = token(no);
        gateway.pay(token, "P-" + token);
        back(token, true).andExpect(redirectedUrl("/payments/" + no + "?app=1"));
        mvc.perform(get("/payments/" + no + "?app=1")).andExpect(content().string(containsString("masaldunyasi://odeme")));
        api(get("/api/v1/payments/orders/" + no)).andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.storyCredits").value(10));
        api(get("/api/v1/payments/orders")).andExpect(jsonPath("$", hasSize(1)));

        long owner = parentId;
        setUp();
        assertThat(parentId).isNotEqualTo(owner);
        api(get("/api/v1/payments/orders/" + no)).andExpect(status().isNotFound());
    }

    @Test
    void notificationBeforeReturnCreditsOnce() throws Exception {
        String token = buyOnWeb("STARTER");
        gateway.pay(token, "P-" + token);
        webhook(token, "yanlis").andExpect(status().isUnauthorized());
        assertThat(gateway.queried).isEmpty();
        webhook(token, ScriptedPaymentGateway.VALID_SIGNATURE).andExpect(status().isOk());
        webhook(token, null).andExpect(status().isOk());
        back(token, false);
        assertThat(balance()).isEqualTo(GIFT + 10);

        gateway.queried.clear();
        webhook("bilinmeyen", null).andExpect(status().isOk());
        back("bilinmeyen", false).andExpect(redirectedUrl("/"));
        assertThat(gateway.queried).as("tanınmayan belirteç iyzico'ya sorulmaz").isEmpty();
    }

    @Test
    void rejectedCardCanBeRetriedWhilePageIsOpen() throws Exception {
        String token = buyOnWeb("STARTER");
        gateway.answer(token, new Result(State.FAILED, null, "10051 Yetersiz bakiye"));
        webhook(token, null);
        age(token, 5);
        checkout.reconcile();
        assertThat(orderStatus(token)).isEqualTo("PENDING");

        gateway.pay(token, "P-" + token);
        checkout.reconcile();
        assertThat(orderStatus(token)).isEqualTo("PAID");

        String second = buyOnWeb("STARTER");
        gateway.answer(second, new Result(State.FAILED, null, "10051 Yetersiz bakiye"));
        back(second, false);
        assertThat(orderStatus(second)).isEqualTo("FAILED");
        mvc.perform(get("/payments/" + orderNo(second))).andExpect(content().string(containsString("Ödeme tamamlanmadı")));
        assertThat(balance()).isEqualTo(GIFT + 10);
    }

    @Test
    void abandonedPageExpiresAfterAFinalQueryAndLatePaymentStillCounts() throws Exception {
        String closedBrowser = buyOnWeb("STARTER");
        String abandoned = buyOnWeb("STARTER");
        gateway.pay(closedBrowser, "P-" + closedBrowser);
        age(closedBrowser, 31);
        age(abandoned, 31);
        checkout.reconcile();
        assertThat(orderStatus(closedBrowser)).isEqualTo("PAID");
        assertThat(orderStatus(abandoned)).isEqualTo("EXPIRED");
        assertThat(gateway.queried).contains(abandoned);

        gateway.pay(abandoned, "P-" + abandoned);
        webhook(abandoned, null);
        assertThat(orderStatus(abandoned)).isEqualTo("PAID");
        assertThat(balance()).isEqualTo(GIFT + 20);
    }

    @Test
    void wrongAmountIsRecordedOnceAndGivesNoCredit() throws Exception {
        String token = buyOnWeb("ADVANCED");
        gateway.answer(token, new Result(State.PAID, new VerifiedPayment("P-" + token, 100, "TRY"), null));
        back(token, false);
        age(token, 40);
        checkout.reconcile();
        checkout.reconcile();
        assertThat(balance()).isEqualTo(GIFT);
        assertThat(orderStatus(token)).isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM payment_events e JOIN payment_orders o ON o.id = e.order_id "
                + "WHERE o.provider_token = ? AND e.event_type = 'AMOUNT_MISMATCH'", Integer.class, token)).isEqualTo(1);
    }

    @Test
    void unreachableProviderKeepsOrderWaiting() throws Exception {
        String token = buyOnWeb("STARTER");
        gateway.pay(token, "P-" + token);
        gateway.unreachable = true;
        back(token, false).andExpect(redirectedUrl("/payments/" + orderNo(token)));
        mvc.perform(get("/payments/" + orderNo(token))).andExpect(content().string(containsString("kontrol ediliyor")));
        webhook(token, null).andExpect(status().isServiceUnavailable());
        age(token, 45);
        checkout.reconcile();
        assertThat(orderStatus(token)).as("sonuç öğrenilemeden süresi doldu denmez").isEqualTo("PENDING");

        gateway.unreachable = false;
        checkout.reconcile();
        assertThat(balance()).isEqualTo(GIFT + 10);

        gateway.unreachable = true;
        mvc.perform(post("/app/credits").session(session).with(csrf()).param("packageCode", "STARTER"))
                .andExpect(redirectedUrl("/app/credits")).andExpect(flash().attribute("problem", containsString("para çekilmedi")));
        api(post("/api/v1/payments/orders").contentType(MediaType.APPLICATION_JSON).content("{\"packageCode\":\"STARTER\"}"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.detail", not(containsString("ulaşılamadı"))));
    }

    @Test
    void orderAttemptsAreLimitedPerAccount() throws Exception {
        for (int i = 0; i < 3; i++) {
            buyOnWeb("STARTER");
        }
        mvc.perform(post("/app/credits").session(session).with(csrf()).param("packageCode", "STARTER"))
                .andExpect(redirectedUrl("/app/credits")).andExpect(flash().attribute("problem", containsString("Çok fazla")));
        assertThat(orderCount()).isEqualTo(3);
    }

    private String buyOnWeb(String code) throws Exception {
        String url = mvc.perform(post("/app/credits").session(session).with(csrf()).param("packageCode", code))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(url).startsWith("https://odeme.example/");
        return url.substring("https://odeme.example/".length());
    }

    private ResultActions back(String token, boolean app) throws Exception {
        return mvc.perform(post("/payments/iyzico/callback" + (app ? "?app=1" : "")).param("token", token));
    }

    private ResultActions webhook(String token, String signature) throws Exception {
        var request = post("/payments/iyzico/webhook").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"%s\",\"status\":\"SUCCESS\",\"iyziPaymentId\":1}".formatted(token));
        return mvc.perform(signature == null ? request : request.header("X-IYZ-SIGNATURE-V3", signature));
    }

    private ResultActions api(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + jwt));
    }

    private void age(String token, int minutes) {
        jdbc.update("UPDATE payment_orders SET created_at = now() - make_interval(mins => ?) WHERE provider_token = ?", minutes, token);
    }

    private String orderNo(String token) {
        return jdbc.queryForObject("SELECT order_no FROM payment_orders WHERE provider_token = ?", String.class, token);
    }

    private String token(String orderNo) {
        return jdbc.queryForObject("SELECT provider_token FROM payment_orders WHERE order_no = ?", String.class, orderNo);
    }

    private String orderStatus(String token) {
        return jdbc.queryForObject("SELECT status FROM payment_orders WHERE provider_token = ?", String.class, token);
    }

    private int orderCount() {
        return jdbc.queryForObject("SELECT count(*) FROM payment_orders WHERE parent_id = ?", Integer.class, parentId);
    }

    private int balance() {
        return jdbc.queryForObject("SELECT story_credit_balance FROM credit_wallets WHERE parent_id = ?", Integer.class, parentId);
    }
}
