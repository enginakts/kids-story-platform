package com.kidstory.backend.dto;

import com.kidstory.backend.entity.CreditPackage;
import com.kidstory.backend.entity.PaymentOrder;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

/** Kredi paketleri ve siparişler (web sayfaları ve mobil API). Tutarlar ekranda gösterilecek biçimdedir. */
public final class PaymentResponses {

    private PaymentResponses() {
    }

    /** available false ise satın alma bu istemcide kapalıdır; paketler doluysa "Yakında" olarak gösterilir. */
    public record Packages(boolean available, List<Package> packages) {
    }

    /**
     * savings: referans birim fiyata göre tasarruf; yalnızca indirimli paketlerde doludur.
     * listPrice: üstü çizili fiyat; yalnızca app.payments.show-list-price açıkken doludur.
     */
    public record Package(String code, String name, int storyCredits, String price, String pricePerCredit, String savings,
                          String listPrice, String badge, int maxChildProfiles, int validityMonths, boolean adFree) {

        public static Package of(CreditPackage p, int referenceUnitKurus, boolean showListPrice) {
            int credits = p.getStoryCredits();
            int savings = p.getListPriceKurus() == null ? 0 : referenceUnitKurus * credits - p.getPriceKurus();
            return new Package(p.getCode(), p.getName(), credits, money(p.getPriceKurus()),
                    money((p.getPriceKurus() + credits / 2) / credits),
                    savings > 0 ? money(savings) : null,
                    showListPrice && p.getListPriceKurus() != null ? money(p.getListPriceKurus()) : null, p.getBadge(),
                    p.getMaxChildProfiles(), p.getValidityMonths(), p.isAdFree());
        }
    }

    public record Order(String orderNo, String status, String statusLabel, String packageName, int storyCredits, String amount,
                        Instant createdAt) {
        public static Order of(PaymentOrder o) {
            return new Order(o.getOrderNo(), o.getStatus().name(), label(o.getStatus()), o.getItems().getFirst().getName(),
                    o.storyCredits(), money(o.getAmountKurus()), o.getCreatedAt());
        }
    }

    public record NewOrder(String packageCode) {
    }

    private static String label(PaymentOrder.Status status) {
        return switch (status) {
            case PENDING -> "Bekliyor";
            case PAID -> "Ödendi";
            case FAILED -> "Başarısız";
            case EXPIRED -> "Süresi doldu";
            case REFUNDED -> "İade edildi";
        };
    }

    /** 25500 → "255 TL", 850 → "8,50 TL". */
    static String money(int kurus) {
        String lira = String.format(Locale.forLanguageTag("tr"), "%,d", kurus / 100);
        return (kurus % 100 == 0 ? lira : lira + String.format(",%02d", kurus % 100)) + " TL";
    }
}
