package com.kidstory.backend;

import com.kidstory.backend.exception.PaymentGatewayException;
import com.kidstory.backend.service.PaymentOrderService.VerifiedPayment;
import com.kidstory.backend.service.payment.PaymentGateway;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Testlerde iyzico'nun yerine geçer: ağ yoktur, her belirtecin sonucunu test belirler. */
public class ScriptedPaymentGateway implements PaymentGateway {

    public static final String VALID_SIGNATURE = "gecerli";

    public final List<Checkout> opened = new CopyOnWriteArrayList<>();
    public final List<String> queried = new CopyOnWriteArrayList<>();
    private final Map<String, Result> results = new ConcurrentHashMap<>();
    private final Map<String, Checkout> pages = new ConcurrentHashMap<>();
    public volatile boolean available = true;
    public volatile boolean unreachable;

    public void reset() {
        opened.clear();
        queried.clear();
        available = true;
        unreachable = false;
    }

    /** Siparişin tutarını olduğu gibi öder. */
    public void pay(String token, String paymentId) {
        Checkout c = pages.get(token);
        results.put(token, new Result(State.PAID, new VerifiedPayment(paymentId, c.amountKurus(), c.currency()), null));
    }

    public void answer(String token, Result result) {
        results.put(token, result);
    }

    @Override
    public boolean available() {
        return available;
    }

    @Override
    public Page open(Checkout checkout) {
        reachable();
        opened.add(checkout);
        String token = UUID.randomUUID().toString();
        pages.put(token, checkout);
        return new Page(token, "https://odeme.example/" + token);
    }

    @Override
    public Result retrieve(String token, String orderNo) {
        queried.add(token);
        reachable();
        return results.getOrDefault(token, new Result(State.UNPAID, null, null));
    }

    @Override
    public boolean authentic(Map<String, Object> notification, String signature) {
        return VALID_SIGNATURE.equals(signature);
    }

    private void reachable() {
        if (unreachable) {
            throw new PaymentGatewayException("ulaşılamadı", new RuntimeException("ağ yok"));
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class Config {

        @Bean
        @Primary
        ScriptedPaymentGateway scriptedPayments() {
            return new ScriptedPaymentGateway();
        }
    }
}
