package com.kidstory.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kidstory.backend.dto.ParentRegisterRequest;
import com.kidstory.backend.entity.PaymentOrder.Channel;
import com.kidstory.backend.entity.PaymentOrder;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.exception.PlanLimitException;
import com.kidstory.backend.repository.StoryRepository;
import com.kidstory.backend.service.AuthService;
import com.kidstory.backend.service.BillingService;
import com.kidstory.backend.service.PaymentOrderService.Completion;
import com.kidstory.backend.service.PaymentOrderService.VerifiedPayment;
import com.kidstory.backend.service.PaymentOrderService;
import com.kidstory.backend.service.PlanExpiryJob;
import com.kidstory.backend.service.ProfileService;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** Sipariş ve kredi defteri: her ödeme tam bir kez kredi verir, defter toplamı her zaman cüzdanla tutar. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({EmbeddedPostgresConfig.class, RecordingEmailSender.Config.class})
@ActiveProfiles("test")
class PaymentOrderTests {

    private static final String PASSWORD = "Parola123!";
    private static final int GIFT = 3;

    @Autowired PaymentOrderService payments;
    @Autowired BillingService billing;
    @Autowired AuthService auth;
    @Autowired StoryRepository stories;
    @Autowired ProfileService profiles;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlanExpiryJob expiry;

    private String pack;
    private long parentId;

    @BeforeEach
    void setUp() {
        pack = "T-" + UUID.randomUUID();
        jdbc.update("INSERT INTO credit_packages (code, name, story_credits, price_kurus, is_active) VALUES (?, 'Deneme', 5, 4990, TRUE)", pack);
        parentId = auth.register(new ParentRegisterRequest(UUID.randomUUID() + "@example.com", PASSWORD, "Ayşe", "Kaya", true),
                "127.0.0.1").getId();
    }

    @AfterEach
    void ledgerMatchesWallet() {
        assertThat(jdbc.queryForList("""
                SELECT w.id FROM credit_wallets w
                WHERE w.parent_id = ? AND w.story_credit_balance - w.story_credit_debt <>
                      (SELECT coalesce(sum(t.story_credit_amount), 0) FROM credit_transactions t WHERE t.wallet_id = w.id)""",
                Long.class, parentId)).as("defter toplamı = bakiye - borç").isEmpty();
    }

    @Test
    void paidOrderAddsCreditsOnlyOnce() {
        String no = order();
        assertThat(balance()).isEqualTo(GIFT);
        VerifiedPayment payment = payment();

        assertThat(payments.complete(no, payment)).isEqualTo(Completion.CREDITED);
        assertThat(payments.complete(no, payment)).isEqualTo(Completion.ALREADY_PROCESSED);

        assertThat(balance()).isEqualTo(GIFT + 5);
        assertThat(status(no)).isEqualTo("PAID");
        assertThat(movements(no, "PURCHASE")).isEqualTo(1);
    }

    @Test
    void simultaneousNotificationsAddCreditsOnce() throws Exception {
        String no = order();
        VerifiedPayment payment = payment();
        Callable<Completion> call = () -> payments.complete(no, payment);

        assertThat(together(List.of(call, call, call, call))).containsExactlyInAnyOrder(Completion.CREDITED,
                Completion.ALREADY_PROCESSED, Completion.ALREADY_PROCESSED, Completion.ALREADY_PROCESSED);
        assertThat(balance()).isEqualTo(GIFT + 5);
    }

    @Test
    void simultaneousOrdersAreAllCredited() throws Exception {
        List<Callable<Completion>> calls = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            String no = order();
            calls.add(() -> payments.complete(no, payment()));
        }

        assertThat(together(calls)).hasSize(4).containsOnly(Completion.CREDITED);
        assertThat(balance()).isEqualTo(GIFT + 20);
    }

    /** Plan bitince yalnızca paketten kalan krediler silinir; hediye krediler, Keşfet'in kapanması ve çocuk sınırı. */
    @Test
    void expiredPlanLosesItsUnusedCreditsButKeepsTheGift() {
        jdbc.update("UPDATE credit_packages SET max_child_profiles = 5 WHERE code = ?", pack);
        String no = order();
        payments.complete(no, payment());
        assertThat(billing.plan(parentId).orElseThrow().until()).isBetween(Instant.now().plus(Duration.ofDays(360)), Instant.now().plus(Duration.ofDays(368)));
        assertThat(billing.childLimit(parentId)).isEqualTo(5);
        spend();
        assertThat(planCredits()).as("önce süreli kredi harcanır").isEqualTo(4);
        expiry.runOnce();
        assertThat(balance()).as("süre dolmadan silinmez").isEqualTo(GIFT + 4);

        endPlan(no);
        assertThatThrownBy(() -> billing.requirePlan(parentId)).isInstanceOf(PlanLimitException.class);
        assertThat(billing.childLimit(parentId)).isEqualTo(2);
        expiry.runOnce();
        expiry.runOnce();
        assertThat(balance()).isEqualTo(GIFT);
        assertThat(planCredits()).isZero();
        // Silinmiş kredi, ödeme sonradan iade edilirse borç yazılmaz; yalnızca harcanan 1 kredi geri alınır
        payments.refund(no, "deneme");
        assertThat(balance() - debt()).isEqualTo(GIFT - 1);
    }

    @Test
    void expiredCreditsCannotBeSpentBeforeTheJobRuns() {
        String no = order();
        payments.complete(no, payment());
        endPlan(no);
        jdbc.update("UPDATE credit_wallets SET story_credit_balance = 5 WHERE parent_id = ?", parentId); // hediyeler bitmiş
        jdbc.update("UPDATE credit_transactions SET story_credit_amount = 0 WHERE transaction_type = 'WELCOME_BONUS' AND wallet_id = (SELECT id FROM credit_wallets WHERE parent_id = ?)", parentId);
        assertThatThrownBy(() -> billing.requireStoryCredit(parentId)).isInstanceOf(PlanLimitException.class);
        assertThatThrownBy(this::spend).isInstanceOf(PlanLimitException.class);
    }

    @Test
    void newPackageExtendsRemainingCreditsButDoesNotReviveExpiredOnes() {
        String first = order();
        payments.complete(first, payment());
        String second = order();
        payments.complete(second, payment());
        endPlan(first);
        expiry.runOnce();
        assertThat(balance()).as("ilk paketin kredileri ikinciyle uzar").isEqualTo(GIFT + 10);

        endPlan(second);
        payments.complete(order(), payment()); // düzenli silme henüz çalışmadı
        assertThat(balance()).isEqualTo(GIFT + 5);
        assertThat(planCredits()).isEqualTo(5);
    }

    @Test
    void failedStoryReturnsTheCreditToItsOwnSource() {
        payments.complete(order(), payment());
        long storyId = spend();
        billing.refundStoryCredit(parentId, stories.findById(storyId).orElseThrow());
        assertThat(planCredits()).isEqualTo(5);
        assertThat(balance()).isEqualTo(GIFT + 5);
    }

    @Test
    void parentIsWarnedInTheLastWeek() {
        String no = order();
        payments.complete(no, payment());
        assertThat(billing.planNotice(parentId)).isEmpty();
        jdbc.update("UPDATE payment_orders SET valid_until = now() + interval '3 days' WHERE order_no = ?", no);
        assertThat(billing.planNotice(parentId).orElseThrow()).contains("kalan 5 plan krediniz silinir");
    }

    /** 1 kredi harcar; kredinin yazıldığı masalı döner. */
    private long spend() {
        long id = jdbc.queryForObject("""
                INSERT INTO stories (parent_id, primary_character_id, primary_location_id, title, theme, narration_style, target_duration_minutes, total_scenes, status)
                SELECT ?, (SELECT min(id) FROM character_bibles), (SELECT min(id) FROM location_bibles), 'Deneme', 'SHARING', 'WARM', 3, 4, 'PENDING' RETURNING id""",
                Long.class, parentId);
        billing.spendStoryCredit(parentId, stories.findById(id).orElseThrow());
        return id;
    }

    private void endPlan(String no) {
        jdbc.update("UPDATE payment_orders SET valid_until = now() - interval '1 minute' WHERE order_no = ?", no);
    }

    private int planCredits() {
        return jdbc.queryForObject("SELECT plan_credit_balance FROM credit_wallets WHERE parent_id = ?", Integer.class, parentId);
    }

    @Test
    void wrongAmountOrCurrencyGivesNoCredit() {
        String no = order();
        assertThat(payments.complete(no, new VerifiedPayment("p-" + no, 100, "TRY"))).isEqualTo(Completion.NEEDS_REVIEW);
        assertThat(payments.complete(no, new VerifiedPayment("p-" + no, 4990, "USD"))).isEqualTo(Completion.NEEDS_REVIEW);

        assertThat(balance()).isEqualTo(GIFT);
        assertThat(status(no)).isEqualTo("PENDING");
        assertThat(events(no, "AMOUNT_MISMATCH")).isEqualTo(2);
    }

    @Test
    void onePaymentCannotPayTwoOrders() {
        VerifiedPayment payment = payment();
        String first = order();
        String second = order();
        payments.complete(first, payment);

        assertThat(payments.complete(second, payment)).isEqualTo(Completion.NEEDS_REVIEW);
        assertThat(balance()).isEqualTo(GIFT + 5);
        assertThat(events(second, "PAYMENT_REUSED")).isEqualTo(1);
    }

    @Test
    void secondPaymentForPaidOrderIsFlagged() {
        String no = order();
        payments.complete(no, payment());

        assertThat(payments.complete(no, payment())).isEqualTo(Completion.NEEDS_REVIEW);
        assertThat(balance()).isEqualTo(GIFT + 5);
        assertThat(events(no, "DUPLICATE_PAYMENT")).isEqualTo(1);
    }

    @Test
    void latePaymentStillCreditsFailedOrExpiredOrder() {
        String failed = order();
        payments.fail(failed, "Kart reddedildi");
        assertThat(status(failed)).isEqualTo("FAILED");
        assertThat(payments.complete(failed, payment())).isEqualTo(Completion.CREDITED);

        String expired = order();
        jdbc.update("UPDATE payment_orders SET status = 'EXPIRED' WHERE order_no = ?", expired);
        assertThat(payments.complete(expired, payment())).isEqualTo(Completion.CREDITED);
        assertThat(balance()).isEqualTo(GIFT + 10);

        payments.fail(failed, "Geç gelen hata");
        assertThat(status(failed)).isEqualTo("PAID");
    }

    @Test
    void priceIsFrozenAndInactivePackageCannotBeBought() {
        String no = order();
        jdbc.update("UPDATE credit_packages SET price_kurus = 9990, story_credits = 1, is_active = FALSE WHERE code = ?", pack);

        assertThat(payments.complete(no, payment())).isEqualTo(Completion.CREDITED);
        assertThat(balance()).isEqualTo(GIFT + 5);
        assertThatThrownBy(this::order).isInstanceOf(NotFoundException.class);
        // fiyatlar onaylanana kadar gerçek paketler kapalı gelir
        assertThatThrownBy(() -> payments.create(parentId, "SMALL", Channel.IYZICO)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void refundTakesCreditsBackOnce() {
        String no = order();
        assertThat(payments.refund(no, "Ödenmemiş")).isFalse();
        VerifiedPayment payment = payment();
        payments.complete(no, payment);

        assertThat(payments.refund(no, "Destek talebi")).isTrue();
        assertThat(payments.refund(no, "Destek talebi")).isFalse();
        assertThat(payments.complete(no, payment)).isEqualTo(Completion.ALREADY_PROCESSED);

        assertThat(balance()).isEqualTo(GIFT);
        assertThat(status(no)).isEqualTo("REFUNDED");
        assertThat(movements(no, "REVERSAL")).isEqualTo(1);
    }

    @Test
    void refundOfSpentCreditsBecomesDebtPaidByNextCredits() {
        String no = order();
        payments.complete(no, payment());
        for (int i = 0; i < 6; i++) {
            billing.spendStoryCredit(parentId, null);
        }
        payments.refund(no, "Kart itirazı"); // bakiye 2, geri alınacak 5

        assertThat(balance()).isZero();
        assertThat(debt()).isEqualTo(3);
        billing.grantStoryCredits(parentId, 1, "Yönetici");
        assertThat(balance()).isZero();
        assertThat(debt()).isEqualTo(2);

        payments.complete(order(), payment());
        assertThat(debt()).isZero();
        assertThat(balance()).isEqualTo(3);
    }

    @Test
    void exportIncludesOrdersAndDeletedAccountLeavesAnonymousOrder() {
        String paid = order();
        payments.complete(paid, payment());
        String pending = order();
        assertThat(profiles.export(parentId).get("siparisler").toString()).contains(paid, "49.90", pending);
        assertThat(profiles.export(parentId).get("krediHareketleri").toString()).contains("Hoş geldin", paid);

        profiles.deleteAccount(parentId, "SİL", PASSWORD);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM payment_orders WHERE parent_id IS NULL AND order_no IN (?, ?)",
                Integer.class, paid, pending)).isEqualTo(2);
        assertThat(payments.refund(paid, "İade")).isTrue();
        assertThat(payments.complete(pending, payment())).isEqualTo(Completion.NEEDS_REVIEW);
        assertThat(status(pending)).isEqualTo("PAID");
        assertThat(events(pending, "ACCOUNT_MISSING")).isEqualTo(1);
    }

    private String order() {
        PaymentOrder order = payments.create(parentId, pack, Channel.IYZICO);
        assertThat(order.getAmountKurus()).isEqualTo(4990);
        return order.getOrderNo();
    }

    private static VerifiedPayment payment() {
        return new VerifiedPayment(UUID.randomUUID().toString(), 4990, "TRY");
    }

    private static <T> List<T> together(List<Callable<T>> calls) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(calls.size())) {
            List<Future<T>> results = new ArrayList<>();
            for (Callable<T> call : calls) {
                results.add(pool.submit(() -> {
                    start.await();
                    return call.call();
                }));
            }
            start.countDown();
            List<T> values = new ArrayList<>();
            for (Future<T> result : results) {
                values.add(result.get());
            }
            return values;
        }
    }

    private int balance() {
        return jdbc.queryForObject("SELECT story_credit_balance FROM credit_wallets WHERE parent_id = ?", Integer.class, parentId);
    }

    private int debt() {
        return jdbc.queryForObject("SELECT story_credit_debt FROM credit_wallets WHERE parent_id = ?", Integer.class, parentId);
    }

    private String status(String no) {
        return jdbc.queryForObject("SELECT status FROM payment_orders WHERE order_no = ?", String.class, no);
    }

    private int movements(String no, String type) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM credit_transactions t JOIN payment_orders o ON o.id = t.order_id
                WHERE o.order_no = ? AND t.transaction_type = ?""", Integer.class, no, type);
    }

    private int events(String no, String type) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM payment_events e JOIN payment_orders o ON o.id = e.order_id
                WHERE o.order_no = ? AND e.event_type = ?""", Integer.class, no, type);
    }
}
