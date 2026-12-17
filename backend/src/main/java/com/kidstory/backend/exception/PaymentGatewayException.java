package com.kidstory.backend.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Ödeme sağlayıcısına ulaşılamadı ya da yanıtı doğrulanamadı. Ayrıntı yalnızca log'a yazılır. */
@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
public class PaymentGatewayException extends RuntimeException {

    public static final String USER_MESSAGE = "Ödeme sayfası şu anda açılamadı. Kartınızdan para çekilmedi; lütfen biraz sonra tekrar deneyin.";

    public PaymentGatewayException(String detail) {
        super(detail);
    }

    public PaymentGatewayException(String detail, Throwable cause) {
        super(detail, cause);
    }
}
