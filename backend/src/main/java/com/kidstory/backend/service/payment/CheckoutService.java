package com.kidstory.backend.service.payment;

import com.kidstory.backend.dto.BillingContactDto;
import com.kidstory.backend.dto.PaymentResponses;
import com.kidstory.backend.entity.CreditPackage;
import com.kidstory.backend.entity.PaymentOrder.Channel;
import com.kidstory.backend.entity.PaymentOrder;
import com.kidstory.backend.exception.ConflictException;
import com.kidstory.backend.exception.PaymentGatewayException;
import com.kidstory.backend.repository.CreditPackageRepository;
import com.kidstory.backend.repository.PaymentOrderRepository;
import com.kidstory.backend.service.BillingContactService;
import com.kidstory.backend.service.PaymentOrderService;
import com.kidstory.backend.service.ProfileService;
import com.kidstory.backend.service.StoryService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Kartla kredi satın alma: sipariş açar, ödeme sayfasını başlatır, sonucu sağlayıcıdan sorup siparişe işler.
 * Sağlayıcıyla konuşurken veritabanı işlemi açık tutulmaz; sipariş ve kredi değişiklikleri PaymentOrderService'tedir.
 * Sonuç üç yoldan gelir: ebeveynin geri dönüşü, iyzico bildirimi ve bekleyen siparişlerin düzenli yoklanması.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CheckoutService {

    static final int MAX_ORDERS_PER_MINUTE = 3;
    /** Ödeme sayfasında geçen süre; sonra sipariş süresi doldu sayılır (geç gelen ödeme yine işlenir). */
    static final Duration PAGE_LIFETIME = Duration.ofMinutes(30);
    /** Sonucu bu süre boyunca belli olmayan siparişin yoklanması bırakılır. */
    static final Duration GIVE_UP = Duration.ofDays(2);
    private static final int BATCH = 50;
    /** Satışa çıkacak paketler: hiçbir paket açık değilken "Yakında" olarak bunlar gösterilir (eski taslaklar gösterilmez). */
    private static final List<String> PLANNED = List.of("STARTER", "ECONOMY", "ADVANCED");

    private final PaymentGateway gateway;
    private final PaymentOrderService orders;
    private final PaymentOrderRepository orderRows;
    private final CreditPackageRepository packages;
    private final BillingContactService contacts;
    private final ProfileService profiles;
    private final StoryService stories;

    @Value("${app.base-url}")
    private String baseUrl;

    /**
     * Mobilde kartla (web sayfasıyla) ödeme. Mağazadaki uygulamada kapalı tutulur: Google Play, dijital ürünlerde kendi
     * ödeme sistemini şart koşar (odeme_ve_paket_plani.md, bölüm 5).
     */
    @Value("${app.payments.mobile-web-checkout}")
    private boolean mobileEnabled;

    @Value("${app.payments.show-list-price}")
    private boolean showListPrice;

    @Value("${app.payments.reference-unit-price-kurus}")
    private int referenceUnitKurus;

    @Value("${app.payments.reconcile-enabled:true}")
    private boolean reconcileEnabled;

    /** Ekranda gösterilen paketler. Satış kapalıyken de fiyatlarıyla görünürler; satın alınabilirliği available() söyler. */
    public List<PaymentResponses.Package> packages() {
        List<CreditPackage> active = packages.findByActiveTrueOrderBySortOrder();
        return (active.isEmpty() ? packages.findByCodeInOrderBySortOrder(PLANNED) : active).stream()
                .map(p -> PaymentResponses.Package.of(p, referenceUnitKurus, showListPrice)).toList();
    }

    /**
     * Uygulamada gösterilen paketler. Satış web'de açık ama uygulamada kapalıysa (mağaza sürümü) boştur: uygulamadan
     * alınamayan, başka yerde satılan paket orada gösterilmez.
     */
    public List<PaymentResponses.Package> mobilePackages() {
        return available() && !mobileEnabled ? List.of() : packages();
    }

    public boolean available() {
        return gateway.available() && !packages.findByActiveTrueOrderBySortOrder().isEmpty();
    }

    public boolean mobileAvailable() {
        return mobileEnabled && available();
    }

    /** Siparişi açar ve ödeme sayfasının adresini döner. Tutar paketten alınır; istemciden yalnızca paket kodu gelir. */
    public Started start(Long parentId, String packageCode, String ip, boolean fromApp) {
        if (!(fromApp ? mobileAvailable() : available())) {
            throw new ConflictException("Satın alma şu anda kapalı.");
        }
        if (!stories.emailVerified(parentId)) {
            throw new ConflictException("Satın almak için önce e-posta adresinizi doğrulayın.");
        }
        BillingContactDto contact = contacts.find(parentId)
                .orElseThrow(() -> new ConflictException("Satın almak için önce telefon ve adresinizi ekleyin."));
        if (orderRows.countByParentIdAndCreatedAtAfter(parentId, Instant.now().minus(Duration.ofMinutes(1))) >= MAX_ORDERS_PER_MINUTE) {
            throw new ConflictException("Çok fazla ödeme denemesi yapıldı. Lütfen bir dakika sonra tekrar deneyin.");
        }

        ProfileService.Overview person = profiles.overview(parentId);
        PaymentOrder order = orders.create(parentId, packageCode, Channel.IYZICO);
        try {
            PaymentGateway.Page page = gateway.open(new PaymentGateway.Checkout(order.getOrderNo(), packageCode,
                    order.getItems().getFirst().getName(), order.getAmountKurus(), order.getCurrency(),
                    new PaymentGateway.Buyer(parentId, person.firstName(), person.lastName(), person.email(), contact, ip),
                    baseUrl + "/payments/iyzico/callback" + (fromApp ? "?app=1" : "")));
            orders.attachToken(order.getOrderNo(), page.token());
            return new Started(order.getOrderNo(), page.url());
        } catch (PaymentGatewayException e) {
            log.warn("Ödeme sayfası açılamadı: sipariş={} neden={}", order.getOrderNo(), e.getMessage());
            orders.fail(order.getOrderNo(), e.getMessage());
            throw e;
        }
    }

    public record Started(String orderNo, String paymentPageUrl) {
    }

    /**
     * Geri dönüş ya da bildirim: belirtecin siparişini sağlayıcıdan sorup işler, sipariş numarasını döner.
     * Bilinmeyen belirteç için sağlayıcıya istek atılmaz. leftPage: ebeveyn ödeme sayfasından döndü, yani ret kesindir;
     * sayfa hâlâ açıkken gelen ret başka kartla yeniden denenebilir ve siparişi kapatmaz.
     */
    public Optional<String> settle(String token, boolean leftPage) {
        return token == null || token.isBlank() ? Optional.empty() : orderRows.findByProviderToken(token).map(order -> {
            apply(order, leftPage);
            return order.getOrderNo();
        });
    }

    @Scheduled(fixedDelayString = "${app.payments.reconcile-interval-ms:60000}", initialDelayString = "${app.payments.reconcile-interval-ms:60000}")
    public void scheduled() {
        if (reconcileEnabled) {
            reconcile();
        }
    }

    /** Ebeveyn geri dönmeden sayfayı kapattıysa ve bildirim gelmediyse ödeme burada bulunur. */
    public void reconcile() {
        if (!gateway.available()) {
            return;
        }
        Instant now = Instant.now();
        for (PaymentOrder order : orderRows.findByStatusAndCreatedAtBeforeOrderByCreatedAtDesc(
                PaymentOrder.Status.PENDING, now.minus(Duration.ofMinutes(2)), Limit.of(BATCH))) {
            Duration age = Duration.between(order.getCreatedAt(), now);
            try {
                boolean pageClosed = age.compareTo(PAGE_LIFETIME) > 0;
                PaymentGateway.State state = order.getProviderToken() == null ? PaymentGateway.State.UNPAID : apply(order, pageClosed);
                if (age.compareTo(GIVE_UP) > 0 || state == PaymentGateway.State.UNPAID && pageClosed) {
                    orders.expire(order.getOrderNo());
                }
            } catch (PaymentGatewayException e) {
                log.warn("Bekleyen sipariş sorgulanamadı: sipariş={} neden={}", order.getOrderNo(), e.getMessage());
                if (age.compareTo(GIVE_UP) > 0) {
                    orders.expire(order.getOrderNo());
                }
                if (e.getCause() != null) {
                    return; // bağlantı sorunu: kalanlar da bekletir, sonraki turda denenir
                }
            } catch (RuntimeException e) {
                log.error("Bekleyen sipariş işlenemedi: sipariş={}", order.getOrderNo(), e);
            }
        }
    }

    private PaymentGateway.State apply(PaymentOrder order, boolean pageClosed) {
        PaymentGateway.Result result = gateway.retrieve(order.getProviderToken(), order.getOrderNo());
        switch (result.state()) {
            case PAID -> orders.complete(order.getOrderNo(), result.payment());
            case FAILED -> {
                if (pageClosed) {
                    orders.fail(order.getOrderNo(), result.reason());
                }
            }
            case IN_REVIEW, UNPAID -> { }
        }
        return result.state();
    }
}
