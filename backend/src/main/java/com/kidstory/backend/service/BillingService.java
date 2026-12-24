package com.kidstory.backend.service;

import com.kidstory.backend.entity.CreditTransaction;
import com.kidstory.backend.entity.CreditWallet;
import com.kidstory.backend.entity.Parent;
import com.kidstory.backend.entity.ParentSubscription;
import com.kidstory.backend.entity.PaymentOrder;
import com.kidstory.backend.entity.Story;
import com.kidstory.backend.entity.SubscriptionPlan;
import com.kidstory.backend.exception.InsufficientCreditsException;
import com.kidstory.backend.exception.NotFoundException;
import com.kidstory.backend.repository.CreditTransactionRepository;
import com.kidstory.backend.repository.CreditWalletRepository;
import com.kidstory.backend.repository.ParentSubscriptionRepository;
import com.kidstory.backend.repository.PaymentOrderRepository;
import com.kidstory.backend.repository.SubscriptionPlanRepository;
import java.util.Optional;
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

    /** Hesabın ekleyebileceği en çok çocuk profili: ücretsiz planın sınırı ya da alınmış en yüksek paketinki. */
    @Transactional(readOnly = true)
    public int childLimit(Long parentId) {
        int free = plans.findByPlanCode(SubscriptionPlan.FREE).orElseThrow().getMaxChildProfiles();
        Integer paid = orders.paidChildLimit(parentId);
        return paid == null ? free : Math.max(free, paid);
    }

    @Transactional(readOnly = true)
    public void requireStoryCredit(Long parentId) {
        if (wallets.findByParentId(parentId).filter(w -> w.getStoryCreditBalance() > 0).isEmpty()) {
            throw new InsufficientCreditsException();
        }
    }

    @Transactional(readOnly = true)
    public Optional<CreditWallet> wallet(Long parentId) {
        return wallets.findByParentId(parentId);
    }

    /**
     * Masal için 1 kredi harcar. Cüzdan @Version ile korunur: aynı anda iki istek gelirse
     * biri OptimisticLockingFailureException alır ve kredi iki kez harcanmaz.
     */
    @Transactional
    public void spendStoryCredit(Long parentId, Story story) {
        CreditWallet wallet = wallets.findByParentId(parentId).orElseThrow(InsufficientCreditsException::new);
        if (wallet.getStoryCreditBalance() < 1) {
            throw new InsufficientCreditsException();
        }
        wallet.setStoryCreditBalance(wallet.getStoryCreditBalance() - 1);
        record(wallet, story, CreditTransaction.Type.STORY_SPEND, -1, 0, "Masal oluşturma");
    }

    /** Üretim kalıcı olarak başarısız olursa harcanan kredi iade edilir. */
    @Transactional
    public void refundStoryCredit(Long parentId, Story story) {
        CreditWallet wallet = wallets.findByParentId(parentId).orElseThrow();
        wallet.addStoryCredits(1);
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
        wallet.addStoryCredits(order.storyCredits());
        record(wallet, null, CreditTransaction.Type.PURCHASE, order.storyCredits(), 0, "Kredi paketi, sipariş " + order.getOrderNo())
                .setOrder(order);
    }

    /** İade edilen siparişin kredisini geri alır; harcanmış kısım cüzdana borç yazılır. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reversePurchasedCredits(PaymentOrder order) {
        CreditWallet wallet = lockedWallet(order);
        wallet.takeBackStoryCredits(order.storyCredits());
        record(wallet, null, CreditTransaction.Type.REVERSAL, -order.storyCredits(), 0, "Ödeme iadesi, sipariş " + order.getOrderNo())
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
