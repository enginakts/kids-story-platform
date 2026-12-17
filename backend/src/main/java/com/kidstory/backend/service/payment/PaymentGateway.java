package com.kidstory.backend.service.payment;

import com.kidstory.backend.dto.BillingContactDto;
import com.kidstory.backend.service.PaymentOrderService.VerifiedPayment;

import java.util.Map;

/** Kartla ödeme sağlayıcısı. Kart bilgisi sağlayıcının kendi sayfasına girilir, bu uygulamaya hiç gelmez. */
public interface PaymentGateway {

    /** Anahtarlar tanımlı değilse false: satın alma kapalıdır. */
    boolean available();

    /** Ödeme sayfasını açar. */
    Page open(Checkout checkout);

    /** Ödemenin sonucunu sağlayıcıdan sorar; tarayıcıdan gelen bilgiye bakılmaz. */
    Result retrieve(String token, String orderNo);

    /** Bildirimin imzası geçerli mi. Krediyi yine retrieve sonucu verir; bildirim yalnızca sorgulamayı başlatır. */
    boolean authentic(Map<String, Object> notification, String signature);

    record Checkout(String orderNo, String packageCode, String packageName, int amountKurus, String currency,
                    Buyer buyer, String callbackUrl) {
    }

    record Buyer(Long parentId, String firstName, String lastName, String email, BillingContactDto contact, String ip) {
    }

    record Page(String token, String url) {
    }

    enum State {
        /** Para alındı ve sağlayıcı onayladı. */
        PAID,
        /** Sağlayıcı ödemeyi güvenlik incelemesine aldı; sonuç sonra belli olur. */
        IN_REVIEW,
        FAILED,
        /** Henüz ödenmedi ya da ödeme sayfası terk edildi. */
        UNPAID
    }

    /** payment yalnızca PAID durumunda doludur. */
    record Result(State state, VerifiedPayment payment, String reason) {
    }
}
