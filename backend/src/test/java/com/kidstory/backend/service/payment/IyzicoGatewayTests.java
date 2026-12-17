package com.kidstory.backend.service.payment;

import com.iyzipay.model.BasketItem;
import com.iyzipay.model.CheckoutForm;
import com.iyzipay.model.CheckoutFormInitialize;
import com.iyzipay.request.CreateCheckoutFormInitializeRequest;
import com.kidstory.backend.dto.BillingContactDto;
import com.kidstory.backend.exception.PaymentGatewayException;
import com.kidstory.backend.service.payment.PaymentGateway.State;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** iyzico eşlemesi ve yanıt denetimi; ağ yoktur, yanıtları test kurar ve SDK'nın imza yöntemiyle imzalar. */
class IyzicoGatewayTests {

    private static final String SECRET = "deneme-gizli";
    private static final String ORDER = "MD-0123456789ABCDEF";
    private static final String TOKEN = "belirtec";

    @Test
    void mapsOrderToCheckoutRequest() {
        AtomicReference<CreateCheckoutFormInitializeRequest> sent = new AtomicReference<>();
        PaymentGateway.Page page = opening(sent, sign(new CheckoutFormInitialize(), SECRET)).open(checkout());
        assertThat(page).isEqualTo(new PaymentGateway.Page(TOKEN, "https://odeme"));

        CreateCheckoutFormInitializeRequest r = sent.get();
        BigDecimal basket = r.getBasketItems().stream().map(BasketItem::getPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(basket).isEqualTo(r.getPrice()).isEqualTo(r.getPaidPrice()).isEqualByComparingTo("255");
        assertThat(r.getBasketId()).isEqualTo(r.getConversationId()).isEqualTo(ORDER);
        assertThat(r.getEnabledInstallments()).containsExactly(1);
        assertThat(r.getCurrency()).isEqualTo("TRY");
        assertThat(r.getBasketItems().getFirst().getItemType()).isEqualTo("VIRTUAL");
        assertThat(r.getBuyer().getGsmNumber()).isEqualTo("+905551234567");
        assertThat(r.getBuyer().getIdentityNumber()).isEqualTo("kimlik");
        assertThat(r.getBillingAddress().getContactName()).isEqualTo("Ayşe Kaya");
        assertThat(r.getShippingAddress()).isSameAs(r.getBillingAddress());
    }

    @Test
    void staysClosedUntilEveryValueIsConfigured() {
        assertThat(new IyzicoGateway("", "", "", null, null).available()).isFalse();
        assertThat(new IyzicoGateway("a", SECRET, "", null, null).available()).as("kimlik değeri uydurulmaz").isFalse();
        assertThat(new IyzicoGateway("a", SECRET, "kimlik", null, null).available()).isTrue();
    }

    @Test
    void refusesUnsignedOrFailedPage() {
        assertThatThrownBy(() -> opening(null, sign(new CheckoutFormInitialize(), "baska")).open(checkout()))
                .isInstanceOf(PaymentGatewayException.class).hasMessageContaining("imza");
        CheckoutFormInitialize failed = new CheckoutFormInitialize();
        failed.setStatus("failure");
        failed.setErrorCode("8");
        assertThatThrownBy(() -> opening(null, failed).open(checkout())).hasMessageContaining("8");
        assertThatThrownBy(() -> opening(null, null).open(checkout())).hasMessageContaining("boş yanıt");
    }

    @Test
    void acceptsOnlySignedApprovedPayment() {
        var paid = answering(form("SUCCESS", 1, "255.00", ORDER)).retrieve(TOKEN, ORDER);
        assertThat(paid.state()).isEqualTo(State.PAID);
        assertThat(paid.payment().amountKurus()).isEqualTo(25500);
        assertThat(paid.payment().providerPaymentId()).isEqualTo("22416032");

        assertThat(answering(form("SUCCESS", 0, "255", ORDER)).retrieve(TOKEN, ORDER).state()).isEqualTo(State.IN_REVIEW);
        assertThat(answering(form("SUCCESS", null, "255", ORDER)).retrieve(TOKEN, ORDER).state()).isEqualTo(State.IN_REVIEW);
        assertThat(answering(form("SUCCESS", -1, "255", ORDER)).retrieve(TOKEN, ORDER).state()).isEqualTo(State.FAILED);
        assertThat(answering(form("FAILURE", null, "255", ORDER)).retrieve(TOKEN, ORDER).state()).isEqualTo(State.FAILED);
        assertThat(answering(form("INIT_THREEDS", null, "255", ORDER)).retrieve(TOKEN, ORDER).state()).isEqualTo(State.UNPAID);

        CheckoutForm tampered = form("SUCCESS", 1, "255", ORDER);
        tampered.setPaidPrice(new BigDecimal("1"));
        assertThatThrownBy(() -> answering(tampered).retrieve(TOKEN, ORDER)).hasMessageContaining("imza");
        assertThatThrownBy(() -> answering(form("SUCCESS", 1, "255", "MD-BASKA")).retrieve(TOKEN, ORDER)).hasMessageContaining("başka");
    }

    @Test
    void credentialProblemIsNotTreatedAsUnpaid() {
        CheckoutForm refused = new CheckoutForm();
        refused.setStatus("failure");
        refused.setErrorCode("1001");
        assertThatThrownBy(() -> answering(refused).retrieve(TOKEN, ORDER)).isInstanceOf(PaymentGatewayException.class);
        refused.setErrorCode("5000");
        assertThat(answering(refused).retrieve(TOKEN, ORDER).state()).isEqualTo(State.UNPAID);
    }

    @Test
    void checksNotificationSignature() {
        Map<String, Object> body = Map.of("iyziEventType", "CHECKOUT_FORM_AUTH", "iyziPaymentId", 42, "token", TOKEN,
                "paymentConversationId", ORDER, "status", "SUCCESS");
        String valid = new CheckoutForm().generateSignature(SECRET, List.of(SECRET + "CHECKOUT_FORM_AUTH42" + TOKEN + ORDER + "SUCCESS"));
        IyzicoGateway gateway = answering(null);
        assertThat(gateway.authentic(body, valid)).isTrue();
        assertThat(gateway.authentic(body, "yanlis")).isFalse();
    }

    private static IyzicoGateway opening(AtomicReference<CreateCheckoutFormInitializeRequest> sent, CheckoutFormInitialize answer) {
        return new IyzicoGateway("anahtar", SECRET, "kimlik", request -> {
            if (sent != null) {
                sent.set(request);
            }
            return answer;
        }, null);
    }

    private static IyzicoGateway answering(CheckoutForm answer) {
        return new IyzicoGateway("anahtar", SECRET, "kimlik", null, request -> answer);
    }

    private static PaymentGateway.Checkout checkout() {
        return new PaymentGateway.Checkout(ORDER, "ECONOMY", "Ekonomik Paket", 25500, "TRY",
                new PaymentGateway.Buyer(7L, "Ayşe", "Kaya", "a@example.com",
                        new BillingContactDto("0555 123 45 67", "İzmir", "Çiçek Mah. No:3"), "127.0.0.1"), "http://localhost/don");
    }

    private static CheckoutFormInitialize sign(CheckoutFormInitialize form, String secret) {
        form.setStatus("success");
        form.setConversationId(ORDER);
        form.setToken(TOKEN);
        form.setPaymentPageUrl("https://odeme");
        form.setSignature(form.generateSignature(secret, List.of(ORDER, TOKEN)));
        return form;
    }

    private static CheckoutForm form(String paymentStatus, Integer fraudStatus, String price, String order) {
        CheckoutForm f = new CheckoutForm();
        f.setStatus("success");
        f.setPaymentStatus(paymentStatus);
        f.setFraudStatus(fraudStatus);
        f.setPaymentId("22416032");
        f.setCurrency("TRY");
        f.setBasketId(order);
        f.setConversationId(order);
        f.setPaidPrice(new BigDecimal(price));
        f.setPrice(new BigDecimal(price));
        f.setToken(TOKEN);
        f.setSignature(f.generateSignature(SECRET, Arrays.asList(paymentStatus, "22416032", "TRY", order, order,
                f.getPaidPrice(), f.getPrice(), TOKEN)));
        return f;
    }
}
