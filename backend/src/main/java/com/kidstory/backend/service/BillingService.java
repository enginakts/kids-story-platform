package com.kidstory.backend.service;

import com.kidstory.backend.entity.CreditPackage;
import com.kidstory.backend.entity.CreditTransaction;
import com.kidstory.backend.entity.CreditWallet;
import com.kidstory.backend.entity.Parent;
import com.kidstory.backend.entity.ParentSubscription;
import com.kidstory.backend.entity.PaymentOrder;
import com.kidstory.backend.entity.PaymentOrderItem;
import com.kidstory.backend.entity.Story;
import com.kidstory.backend.entity.SubscriptionPlan;
import com.kidstory.backend.exception.InsufficientCreditsException;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.exception.PlanLimitException;
import com.kidstory.backend.repository.CreditTransactionRepository;
import com.kidstory.backend.repository.CreditWalletRepository;
import com.kidstory.backend.repository.ParentSubscriptionRepository;
import com.kidstory.backend.repository.PaymentOrderRepository;
import com.kidstory.backend.repository.SubscriptionPlanRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BillingService {

    private final SubscriptionPlanRepository plans;
    private final ParentSubscriptionRepository subscriptions;
    private final CreditWalletRepository wallets;
    private final CreditTransactionRepository transactions;
    private final PaymentOrderRepository orders;

    /** Yeni ebeveyne ücretsiz planı, cüzdanı ve hoş geldin kredilerini tanımlar. */
    @Transactional
    public void openFreeAccount(Parent parent) {
        SubscriptionPlan free = plans.findByPlanCode(SubscriptionPlan.FREE).orElseThrow();

        ParentSubscription subscription = new ParentSubscription();
        subscription.setParent(parent);
        subscription.setPlan(free);
        subscriptions.save(subscription);

        CreditWallet wallet = new CreditWallet();
        wallet.setParent(parent);
        wallet.setStoryCreditBalance(free.getMonthlyStoryCredits());
        wallet.setInteractiveCreditBalance(free.getInteractiveCredits());
        wallets.save(wallet);

        record(wallet, null, CreditTransaction.Type.WELCOME_BONUS, free.getMonthlyStoryCredits(),
                free.getInteractiveCredits(), "Hoş geldin kredileri");
    }

    static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("tr")).withZone(ISTANBUL);
    /** Planın bitmesine bu kadar kala ebeveyn uyarılır. */
    static final Duration REMIND_BEFORE = Duration.ofDays(7);

    /** Geçerli plan. Birden çok paket alındıysa en geç biten süre, en yüksek çocuk sınırı ve varsa reklamsızlık geçerlidir. */
    public record Plan(Instant until, int childLimit, boolean adFree) {

        public String untilText() {
            return DAY.format(until);
        }

        private static Optional<Plan> of(List<PaymentOrder> orders) {
            return orders.stream().map(PaymentOrder::getValidUntil).max(Comparator.naturalOrder()).map(until -> new Plan(until,
                    packages(orders).mapToInt(CreditPackage::getMaxChildProfiles).max().orElse(0),
                    packages(orders).anyMatch(CreditPackage::isAdFree)));
        }

        private static Stream<CreditPackage> packages(List<PaymentOrder> orders) {
            return orders.stream().flatMap(o -> o.getItems().stream()).map(PaymentOrderItem::getCreditPackage);
        }
    }

    /** Hesabın geçerli planı; paket almamış ya da süresi bitmişse boş. */
    @Transactional(readOnly = true)
    public Optional<Plan> plan(Long parentId) {
        return Plan.of(paidOrders(parentId));
    }

    /** Plan 7 gün içinde bitiyorsa ebeveyne gösterilecek uyarı. */
    @Transactional(readOnly = true)
    public Optional<String> planNotice(Long parentId) {
        return plan(parentId).filter(p -> p.until().isBefore(Instant.now().plus(REMIND_BEFORE))).map(p -> {
            int credits = wallets.findByParentId(parentId).map(CreditWallet::planCredits).orElse(0);
            return "Planınız " + p.untilText() + " günü bitiyor; " + (credits > 0 ? "kalan " + credits + " plan krediniz silinir ve " : "")
                    + "Keşfet kapanır. Bitmeden yeni paket alırsanız kalan kredilerinizin süresi de uzar.";
        });
    }

    /** Satın alma gününden paketin süresi kadar sonraki günün sonu (Türkiye saati). */
    static Instant validUntil(PaymentOrder order) {
        int months = order.getItems().stream().mapToInt(PaymentOrderItem::getValidityMonths).max().orElseThrow();
        return order.getPaidAt().atZone(ISTANBUL).toLocalDate().plusMonths(months).atTime(23, 59, 59).atZone(ISTANBUL).toInstant();
    }

    private List<PaymentOrder> paidOrders(Long parentId) {
        return orders.findByParentIdAndStatusAndValidUntilAfter(parentId, PaymentOrder.Status.PAID, Instant.now());
    }

    /** Planı bitmiş hesabın kullanılmamış plan kredilerini siler (PlanExpiryJob). Hediye krediler kalır. */
    @Transactional
    public void expirePlanCredits(Long parentId) {
        wallets.findForUpdate(parentId).filter(w -> paidOrders(parentId).isEmpty()).ifPresent(this::expire);
    }

    private void expire(CreditWallet wallet) {
        int expired = wallet.expirePlanCredits();
        if (expired > 0) {
            record(wallet, null, CreditTransaction.Type.EXPIRY, -expired, 0, "Plan süresi bitti");
        }
    }

    /** Hesabın ekleyebileceği en çok çocuk profili: ücretsiz planın sınırı ya da geçerli planınki. Plan bitince ekli çocuklar kalır. */
    @Transactional(readOnly = true)
    public int childLimit(Long parentId) {
        int free = plans.findByPlanCode(SubscriptionPlan.FREE).orElseThrow().getMaxChildProfiles();
        return Math.max(free, plan(parentId).map(Plan::childLimit).orElse(0));
    }

    /** Keşfet yalnızca geçerli planı olan hesaplara açıktır; hediye krediler yetmez, iade edilen ya da süresi biten paket sayılmaz. */
    @Transactional(readOnly = true)
    public void requirePlan(Long parentId) {
        if (plan(parentId).isEmpty()) {
            throw new PlanLimitException("PLAN_REQUIRED",
                    "Keşfet'te diğer ailelerin masallarını okumak ve dinlemek için bir kredi paketi seçmeniz gerekir.");
        }
    }

    @Transactional(readOnly = true)
    public void requireStoryCredit(Long parentId) {
        boolean active = plan(parentId).isPresent();
        if (wallets.findByParentId(parentId).filter(w -> w.getStoryCreditBalance() - (active ? 0 : w.planCredits()) > 0).isEmpty()) {
            throw new InsufficientCreditsException();
        }
    }

    @Transactional(readOnly = true)
    public Optional<CreditWallet> wallet(Long parentId) {
        return wallets.findByParentId(parentId);
    }

    /**
     * Masal için 1 kredi harcar; önce süreli plan kredileri gider. Cüzdan @Version ile korunur: aynı anda iki istek gelirse
     * biri OptimisticLockingFailureException alır ve kredi iki kez harcanmaz.
     */
    @Transactional
    public void spendStoryCredit(Long parentId, Story story) {
        CreditWallet wallet = wallets.findByParentId(parentId).orElseThrow(InsufficientCreditsException::new);
        if (paidOrders(parentId).isEmpty()) {
            expire(wallet); // süresi biten kredi, düzenli silme çalışmadan da harcanamaz
        }
        if (wallet.getStoryCreditBalance() < 1) {
            throw new InsufficientCreditsException();
        }
        boolean fromPlan = wallet.spendStoryCredit();
        record(wallet, story, CreditTransaction.Type.STORY_SPEND, -1, 0, "Masal oluşturma").setFromPlan(fromPlan);
    }

    /** Üretim kalıcı olarak başarısız olursa harcanan kredi iade edilir. Plan bu arada bittiyse kredi yanmaz, süresiz döner. */
    @Transactional
    public void refundStoryCredit(Long parentId, Story story) {
        CreditWallet wallet = wallets.findByParentId(parentId).orElseThrow();
        boolean fromPlan = transactions.findFirstByStoryIdAndTransactionTypeOrderByIdDesc(story.getId(), CreditTransaction.Type.STORY_SPEND)
                .filter(CreditTransaction::isFromPlan).isPresent();
        if (fromPlan && plan(parentId).isPresent()) {
            wallet.addPlanCredits(1);
        } else {
            wallet.addStoryCredits(1);
        }
        record(wallet, story, CreditTransaction.Type.REFUND, 1, 0, "Masal oluşturulamadı, kredi iadesi");
    }

    /** Yönetici, bir ebeveynin masal kredisini artırır. İşlem cüzdan geçmişine ADMIN_ADJUSTMENT olarak yazılır. */
    @Transactional
    public CreditWallet grantStoryCredits(Long parentId, int amount, String description) {
        CreditWallet wallet = wallets.findByParentId(parentId).orElseThrow(() -> new NotFoundException("Cüzdan bulunamadı"));
        wallet.addStoryCredits(amount);
        record(wallet, null, CreditTransaction.Type.ADMIN_ADJUSTMENT, amount, 0, description);
        return wallet;
    }

    /**
     * Yönetici, yanlışlıkla eklenen ya da kötüye kullanılan krediyi geri alır. Bakiye eksiye düşmez:
     * bakiyeden fazlası istenirse işlem yapılmaz. Cüzdan geçmişine ADMIN_ADJUSTMENT (eksi) olarak yazılır.
     */
    @Transactional
    public CreditWallet removeStoryCredits(Long parentId, int amount, String description) {
        CreditWallet wallet = wallets.findByParentId(parentId).orElseThrow(() -> new NotFoundException("Cüzdan bulunamadı"));
        if (amount > wallet.getStoryCreditBalance()) {
            throw new com.kidstory.backend.exception.FieldValidationException("amount",
                    "Bakiyede " + wallet.getStoryCreditBalance() + " kredi var; daha fazlası düşülemez");
        }
        wallet.setStoryCreditBalance(wallet.getStoryCreditBalance() - amount);
        record(wallet, null, CreditTransaction.Type.ADMIN_ADJUSTMENT, -amount, 0, description);
        return wallet;
    }

    /** Ödenen siparişin kredisini yazar. Yalnızca PaymentOrderService, siparişi kilitleyip doğruladıktan sonra çağırır. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void addPurchasedCredits(PaymentOrder order) {
        CreditWallet wallet = lockedWallet(order);
        // Eski plan bittiyse onun kredileri yeni planla geri gelmez; bitmediyse hepsinin süresi uzar
        if (paidOrders(order.getParent().getId()).stream().allMatch(o -> o.getId().equals(order.getId()))) {
            expire(wallet);
        }
        wallet.addPlanCredits(order.storyCredits());
        record(wallet, null, CreditTransaction.Type.PURCHASE, order.storyCredits(), 0, "Kredi paketi, sipariş " + order.getOrderNo())
                .setOrder(order);
    }

    /** İade edilen siparişin kredisini geri alır; harcanmış kısım cüzdana borç yazılır, süresi dolup silinmiş kısım yazılmaz. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reversePurchasedCredits(PaymentOrder order) {
        CreditWallet wallet = lockedWallet(order);
        long expired = transactions.expiredSince(wallet.getId(), order.getPaidAt());
        int amount = (int) Math.max(0, order.storyCredits() - expired);
        wallet.takeBackStoryCredits(amount);
        record(wallet, null, CreditTransaction.Type.REVERSAL, -amount, 0, "Ödeme iadesi, sipariş " + order.getOrderNo())
                .setOrder(order);
    }

    private CreditWallet lockedWallet(PaymentOrder order) {
        return wallets.findForUpdate(order.getParent().getId()).orElseThrow(() -> new NotFoundException("Cüzdan bulunamadı"));
    }

    private CreditTransaction record(CreditWallet wallet, Story story, CreditTransaction.Type type, int storyAmount,
                        int interactiveAmount, String description) {
        CreditTransaction transaction = new CreditTransaction();
        transaction.setWallet(wallet);
        transaction.setStory(story);
        transaction.setTransactionType(type);
        transaction.setStoryCreditAmount(storyAmount);
        transaction.setInteractiveCreditAmount(interactiveAmount);
        transaction.setDescription(description);
        return transactions.save(transaction);
    }
}
