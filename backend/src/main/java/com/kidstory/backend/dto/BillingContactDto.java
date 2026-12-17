package com.kidstory.backend.dto;

/** Ödeme ve fatura için telefon ve adres (web formu ve mobil API). Kurallar BillingContactService içinde denetlenir. */
public record BillingContactDto(String phone, String city, String address) {
}
