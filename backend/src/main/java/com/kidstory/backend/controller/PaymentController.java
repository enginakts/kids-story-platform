package com.kidstory.backend.controller;

import com.kidstory.backend.dto.PaymentResponses;
import com.kidstory.backend.service.PaymentOrderService;
import com.kidstory.backend.service.payment.CheckoutService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.List;

/** Kredi paketleri ve siparişler (mobil). Web karşılığı: CreditPageController. */
@ApiController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final CheckoutService checkout;
    private final PaymentOrderService orders;

    @GetMapping("/packages")
    PaymentResponses.Packages packages() {
        boolean available = checkout.mobileAvailable();
        return new PaymentResponses.Packages(available,
                available ? checkout.packages() : List.of());
    }

    /** Sipariş açar; uygulama dönen adresi telefonun tarayıcısında açar. */
    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    CheckoutService.Started start(@AuthenticationPrincipal Jwt jwt, @RequestBody PaymentResponses.NewOrder request,
                                  HttpServletRequest http) {
        return checkout.start(parentId(jwt), request.packageCode(), http.getRemoteAddr(), true);
    }

    @GetMapping("/orders")
    List<PaymentResponses.Order> history(@AuthenticationPrincipal Jwt jwt) {
        return orders.history(parentId(jwt));
    }

    /** Ödeme dönüşünde uygulamanın yokladığı durum. */
    @GetMapping("/orders/{orderNo}")
    PaymentResponses.Order order(@AuthenticationPrincipal Jwt jwt, @PathVariable String orderNo) {
        return orders.find(parentId(jwt), orderNo);
    }

    private Long parentId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
