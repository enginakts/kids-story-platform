package com.kidstory.backend.service.payment;

import com.iyzipay.model.Address;
import com.iyzipay.model.BasketItem;
import com.iyzipay.model.BasketItemType;
import com.iyzipay.model.Buyer;
import com.iyzipay.model.Locale;
import com.iyzipay.model.PaymentGroup;
import com.iyzipay.request.CreateCheckoutFormInitializeRequest;

import java.math.BigDecimal;
import java.util.List;

/** Siparişi iyzico'nun ödeme formu isteğine çevirir (odeme_ve_paket_plani.md, bölüm 4.4). */
final class IyzicoCheckoutRequestMapper {

    private static final String COUNTRY = "Turkey";

    private IyzicoCheckoutRequestMapper() {
    }

    static CreateCheckoutFormInitializeRequest map(PaymentGateway.Checkout checkout, String identityNumber) {
        BigDecimal price = BigDecimal.valueOf(checkout.amountKurus(), 2);
        Address address = address(checkout.buyer());

        CreateCheckoutFormInitializeRequest request = new CreateCheckoutFormInitializeRequest();
        request.setLocale(Locale.TR.getValue());
        request.setConversationId(checkout.orderNo());
        request.setBasketId(checkout.orderNo());
        request.setPrice(price);
        request.setPaidPrice(price);
        request.setCurrency(checkout.currency());
        request.setPaymentGroup(PaymentGroup.PRODUCT.name());
        request.setCallbackUrl(checkout.callbackUrl());
        request.setEnabledInstallments(List.of(1)); // tek çekim: ödenen tutar her zaman paket fiyatıdır
        request.setBuyer(buyer(checkout.buyer(), identityNumber));
        request.setBillingAddress(address);
        request.setShippingAddress(address);
        request.setBasketItems(List.of(item(checkout, price)));
        return request;
    }

    private static Buyer buyer(PaymentGateway.Buyer source, String identityNumber) {
        Buyer buyer = new Buyer();
        buyer.setId("P" + source.parentId());
        buyer.setName(source.firstName());
        buyer.setSurname(source.lastName());
        buyer.setIdentityNumber(identityNumber);
        buyer.setEmail(source.email());
        buyer.setGsmNumber("+9" + source.contact().phone().replace(" ", "")); // 0555 123 45 67 → +905551234567
        buyer.setRegistrationAddress(source.contact().address());
        buyer.setCity(source.contact().city());
        buyer.setCountry(COUNTRY);
        buyer.setIp(source.ip());
        return buyer;
    }

    private static Address address(PaymentGateway.Buyer source) {
        Address address = new Address();
        address.setContactName(source.firstName() + " " + source.lastName());
        address.setAddress(source.contact().address());
        address.setCity(source.contact().city());
        address.setCountry(COUNTRY);
        return address;
    }

    private static BasketItem item(PaymentGateway.Checkout checkout, BigDecimal price) {
        BasketItem item = new BasketItem();
        item.setId(checkout.packageCode());
        item.setName(checkout.packageName());
        item.setCategory1("Dijital içerik");
        item.setItemType(BasketItemType.VIRTUAL.name());
        item.setPrice(price);
        return item;
    }
}
