package com.kidstory.backend.controller;

import com.kidstory.backend.exception.PaymentGatewayException;
import com.kidstory.backend.service.PaymentOrderService;
import com.kidstory.backend.service.payment.CheckoutService;
import com.kidstory.backend.service.payment.PaymentGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URI;
import java.util.Map;

/**
 * iyzico'dan dönüş. Bu adresler oturumsuzdur: istek iyzico'nun sitesinden (ya da mobil uygulamanın açtığı tarayıcıdan)
 * geldiği için ebeveynin çerezi bulunmaz. Gelen içerikten yalnızca belirteç alınır; ödemenin sonucu iyzico'dan sorulur.
 */
@Slf4j
@Controller
@RequestMapping("/payments")
@RequiredArgsConstructor
public class PaymentReturnController {

    private final CheckoutService checkout;
    private final PaymentOrderService orders;
    private final PaymentGateway gateway;

    /** Ödeme sayfası ebeveynin tarayıcısını buraya gönderir. */
    @PostMapping("/iyzico/callback")
    ResponseEntity<Void> callback(@RequestParam(required = false) String token, @RequestParam(defaultValue = "0") String app) {
        String orderNo;
        try {
            orderNo = checkout.settle(token, true).orElse(null);
        } catch (PaymentGatewayException e) {
            log.warn("Ödeme dönüşünde sonuç alınamadı, sipariş yoklanacak: {}", e.getMessage());
            orderNo = orders.numberByToken(token).orElse(null);
        }
        String target = orderNo == null ? "/" : "/payments/" + orderNo + ("1".equals(app) ? "?app=1" : "");
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create(target)).build();
    }

    /**
     * iyzico bildirimi (webhook). Yalnızca sorgulamayı başlatır; krediyi her zaman iyzico'dan sorulan sonuç verir.
     * İmza başlığı iyzico hesabında açılınca gelir. 2xx dönmezse iyzico yeniden dener; tanınmayan belirteç 200 alır.
     */
    @PostMapping("/iyzico/webhook")
    ResponseEntity<Void> webhook(@RequestBody Map<String, Object> body,
                                 @RequestHeader(name = "X-IYZ-SIGNATURE-V3", required = false) String signature) {
        if (signature != null && !gateway.authentic(body, signature)) {
            log.warn("İmzası geçersiz ödeme bildirimi reddedildi");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            checkout.settle(body.get("token") instanceof String token ? token : null, false);
            return ResponseEntity.ok().build();
        } catch (PaymentGatewayException e) {
            log.warn("Ödeme bildirimi işlenemedi: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
    }

    /** Sonuç sayfası. Sipariş numarası tahmin edilemez; sayfada kişisel bilgi gösterilmez. */
    @GetMapping("/{orderNo}")
    String result(@PathVariable String orderNo, @RequestParam(defaultValue = "0") String app, Model model) {
        model.addAttribute("order", orders.byNumber(orderNo));
        model.addAttribute("fromApp", "1".equals(app));
        return "payment-result";
    }
}
