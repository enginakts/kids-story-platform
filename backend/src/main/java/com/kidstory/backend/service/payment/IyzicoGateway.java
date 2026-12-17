package com.kidstory.backend.service.payment;

import com.iyzipay.HashValidator;
import com.iyzipay.Options;
import com.iyzipay.model.CheckoutForm;
import com.iyzipay.model.CheckoutFormInitialize;
import com.iyzipay.model.Locale;
import com.iyzipay.request.CreateCheckoutFormInitializeRequest;
import com.iyzipay.request.RetrieveCheckoutFormRequest;
import com.kidstory.backend.exception.PaymentGatewayException;
import com.kidstory.backend.service.PaymentOrderService.VerifiedPayment;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * iyzico Ödeme Formu (Checkout Form), resmi Java SDK'sıyla. İstekleri SDK imzalar; yanıtların imzası burada doğrulanır.
 *
 * iyzico alıcının kimlik numarasını zorunlu tutar ama ebeveynden istenmez (karar). Değer uydurulmaz: iyzico'nun yazılı
 * olarak bildirdiği değer IYZICO_IDENTITY_NUMBER ile tanımlanana kadar satın alma kapalı kalır.
 */
@Slf4j
@Component
class IyzicoGateway implements PaymentGateway {

    private static final String SUCCESS = "success";
    /** İsteğin imzası ya da API anahtarı geçersiz: ödemenin sonucu hakkında bir şey söylemez. */
    private static final Set<String> CREDENTIAL_ERRORS = Set.of("1000", "1001");
    /** SDK'nın kendi zaman aşımı 140 saniyedir ve değiştirilemez. */
    private static final int TIMEOUT_SECONDS = 25;

    private final String apiKey;
    private final String secretKey;
    private final String identityNumber;
    private final Function<CreateCheckoutFormInitializeRequest, CheckoutFormInitialize> initialize;
    private final Function<RetrieveCheckoutFormRequest, CheckoutForm> retrieve;

    @Autowired
    IyzicoGateway(@Value("${app.payments.iyzico.base-url}") String baseUrl,
                  @Value("${app.payments.iyzico.api-key}") String apiKey,
                  @Value("${app.payments.iyzico.secret-key}") String secretKey,
                  @Value("${app.payments.iyzico.identity-number}") String identityNumber) {
        this(apiKey.strip(), secretKey.strip(), identityNumber.strip(), options(baseUrl, apiKey.strip(), secretKey.strip()));
    }

    private IyzicoGateway(String apiKey, String secretKey, String identityNumber, Options options) {
        this(apiKey, secretKey, identityNumber, r -> CheckoutFormInitialize.create(r, options), r -> CheckoutForm.retrieve(r, options));
    }

    /** Testler iyzico'nun yerine kendi yanıtlarını verir. */
    IyzicoGateway(String apiKey, String secretKey, String identityNumber,
                  Function<CreateCheckoutFormInitializeRequest, CheckoutFormInitialize> initialize,
                  Function<RetrieveCheckoutFormRequest, CheckoutForm> retrieve) {
        this.apiKey = apiKey;
        this.secretKey = secretKey;
        this.identityNumber = identityNumber;
        this.initialize = initialize;
        this.retrieve = retrieve;
        if (!apiKey.isEmpty() && !available()) {
            log.warn("iyzico anahtarı var ama IYZICO_SECRET_KEY ya da IYZICO_IDENTITY_NUMBER eksik; satın alma kapalı");
        }
    }

    private static Options options(String baseUrl, String apiKey, String secretKey) {
        Options options = new Options();
        options.setBaseUrl(baseUrl);
        options.setApiKey(apiKey);
        options.setSecretKey(secretKey);
        return options;
    }

    @Override
    public boolean available() {
        return !apiKey.isEmpty() && !secretKey.isEmpty() && !identityNumber.isEmpty();
    }

    @Override
    public Page open(Checkout checkout) {
        CreateCheckoutFormInitializeRequest request = IyzicoCheckoutRequestMapper.map(checkout, identityNumber);
        CheckoutFormInitialize form = call(() -> initialize.apply(request));
        if (!SUCCESS.equals(form.getStatus()) || form.getToken() == null || form.getPaymentPageUrl() == null) {
            throw new PaymentGatewayException("iyzico ödeme sayfası açılmadı: " + error(form.getErrorCode(), form.getErrorMessage()));
        }
        if (!form.verifySignature(secretKey)) {
            throw new PaymentGatewayException("iyzico yanıtının imzası doğrulanamadı");
        }
        return new Page(form.getToken(), form.getPaymentPageUrl());
    }

    @Override
    public Result retrieve(String token, String orderNo) {
        RetrieveCheckoutFormRequest request = new RetrieveCheckoutFormRequest();
        request.setLocale(Locale.TR.getValue());
        request.setConversationId(orderNo);
        request.setToken(token);
        CheckoutForm form = call(() -> retrieve.apply(request));

        String error = error(form.getErrorCode(), form.getErrorMessage());
        if (form.getErrorCode() != null && CREDENTIAL_ERRORS.contains(form.getErrorCode())) {
            throw new PaymentGatewayException("iyzico isteği kabul etmedi: " + error);
        }
        if ("FAILURE".equals(form.getPaymentStatus())) {
            return new Result(State.FAILED, null, error);
        }
        if (!SUCCESS.equals(form.getStatus()) || !"SUCCESS".equals(form.getPaymentStatus())) {
            return new Result(State.UNPAID, null, error);
        }

        if (!form.verifySignature(secretKey)) {
            throw new PaymentGatewayException("iyzico yanıtının imzası doğrulanamadı: " + orderNo);
        }
        if (!orderNo.equals(form.getBasketId()) || !orderNo.equals(form.getConversationId()) || !token.equals(form.getToken())) {
            throw new PaymentGatewayException("iyzico yanıtı başka bir siparişe ait: " + orderNo);
        }
        return switch (form.getFraudStatus()) {
            case 1 -> new Result(State.PAID, new VerifiedPayment(form.getPaymentId(), kurus(form.getPaidPrice()), form.getCurrency()), null);
            case -1 -> new Result(State.FAILED, null, "Güvenlik incelemesinde reddedildi");
            case null, default -> new Result(State.IN_REVIEW, null, "Güvenlik incelemesinde");
        };
    }

    /** Belge: HMACSHA256(secretKey + iyziEventType + iyziPaymentId + token + paymentConversationId + status). */
    @Override
    public boolean authentic(Map<String, Object> body, String signature) {
        String message = secretKey + text(body, "iyziEventType") + text(body, "iyziPaymentId") + text(body, "token")
                + text(body, "paymentConversationId") + text(body, "status");
        return HashValidator.hashValid(new CheckoutForm().generateSignature(secretKey, List.of(message)), signature);
    }

    private static <T> T call(Supplier<T> request) {
        CompletableFuture<T> answer = new CompletableFuture<>();
        Thread.ofVirtual().start(() -> {
            try {
                answer.complete(request.get());
            } catch (Throwable e) {
                answer.completeExceptionally(e);
            }
        });
        try {
            T body = answer.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (body == null) {
                throw new PaymentGatewayException("iyzico boş yanıt verdi");
            }
            return body;
        } catch (ExecutionException e) {
            throw new PaymentGatewayException("iyzico'ya ulaşılamadı", e.getCause());
        } catch (TimeoutException e) {
            throw new PaymentGatewayException("iyzico zamanında yanıt vermedi", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PaymentGatewayException("iyzico isteği kesildi", e);
        }
    }

    private static int kurus(BigDecimal amount) {
        try {
            return amount.movePointRight(2).intValueExact();
        } catch (ArithmeticException e) {
            throw new PaymentGatewayException("iyzico tutarı okunamadı", e);
        }
    }

    private static String text(Map<String, Object> body, String field) {
        Object value = body.get(field);
        return value == null ? "" : value.toString();
    }

    private static String error(String code, String message) {
        return code == null && message == null ? null : code + " " + message;
    }
}
