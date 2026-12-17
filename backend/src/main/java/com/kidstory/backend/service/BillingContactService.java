package com.kidstory.backend.service;

import com.kidstory.backend.dto.BillingContactDto;
import com.kidstory.backend.entity.BillingContact;
import com.kidstory.backend.exception.FieldValidationException;
import com.kidstory.backend.repository.BillingContactRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Ebeveynin ödeme ve fatura için kaydettiği telefon ve adres: ekleme, değiştirme, silme. */
@Service
@RequiredArgsConstructor
public class BillingContactService {

    static final int CITY_MAX = 50;
    static final int ADDRESS_MIN = 10;
    static final int ADDRESS_MAX = 300;

    private final BillingContactRepository contacts;

    /** Telefon okunur biçimde döner: 0555 123 45 67. */
    @Transactional(readOnly = true)
    public Optional<BillingContactDto> find(Long parentId) {
        return contacts.findById(parentId).map(BillingContactService::dto);
    }

    @Transactional
    public BillingContactDto save(Long parentId, BillingContactDto input) {
        String phone = normalizePhone(input.phone());
        String city = clean(input.city());
        String address = clean(input.address());
        if (phone == null) {
            throw new FieldValidationException("phone", "Geçerli bir cep telefonu girin (05XX XXX XX XX)");
        }
        if (city.length() < 2 || city.length() > CITY_MAX || !city.matches("[\\p{L} .'-]+")) {
            throw new FieldValidationException("city", "Geçerli bir il girin");
        }
        if (address.length() < ADDRESS_MIN || address.length() > ADDRESS_MAX) {
            throw new FieldValidationException("address", "Adres " + ADDRESS_MIN + "-" + ADDRESS_MAX + " karakter olmalıdır");
        }
        BillingContact contact = contacts.findById(parentId).orElseGet(BillingContact::new);
        contact.setParentId(parentId);
        contact.setPhone(phone);
        contact.setCity(city);
        contact.setAddress(address);
        return dto(contacts.save(contact));
    }

    @Transactional
    public void delete(Long parentId) {
        contacts.deleteById(parentId);
    }

    /** "0555 123 45 67", "+90 (555) 123-45-67" gibi yazımları +905551234567 yapar; Türkiye cep numarası değilse null. */
    static String normalizePhone(String raw) {
        if (raw == null || !raw.strip().matches("\\+?[0-9 ()./-]+")) {
            return null;
        }
        String digits = raw.replaceAll("\\D", "").replaceFirst("^(0090|90|0)", "");
        return digits.matches("5[0-9]{9}") ? "+90" + digits : null;
    }

    private static BillingContactDto dto(BillingContact c) {
        String d = c.getPhone().substring(3);
        return new BillingContactDto("0" + d.substring(0, 3) + " " + d.substring(3, 6) + " " + d.substring(6, 8) + " " + d.substring(8),
                c.getCity(), c.getAddress());
    }

    /** Satır sonları ve art arda boşluklar tek boşluğa iner. */
    private static String clean(String value) {
        return value == null ? "" : value.replaceAll("[\\s\\p{Cntrl}]+", " ").strip();
    }
}
