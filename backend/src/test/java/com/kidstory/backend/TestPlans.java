package com.kidstory.backend;

import com.jayway.jsonpath.JsonPath;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Testler için geçerli planı olan hesap (Keşfet yalnızca onlara açıktır). */
final class TestPlans {

    private TestPlans() {
    }

    /** Erişim belirtecinin sahibine ödenmiş bir sipariş yazar; ikinci çağrı bir şey değiştirmez. */
    static void give(JdbcTemplate jdbc, String accessToken) {
        String payload = new String(Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]), StandardCharsets.UTF_8);
        long parentId = Long.parseLong(JsonPath.read(payload, "$.sub"));
        jdbc.update("""
                INSERT INTO payment_orders (order_no, parent_id, channel, status, amount_kurus, currency, provider_payment_id, paid_at, valid_until)
                VALUES (?, ?, 'IYZICO', 'PAID', 9900, 'TRY', ?, now(), now() + interval '3 months') ON CONFLICT DO NOTHING""", "PLAN-" + parentId, parentId, "plan-" + parentId);
    }
}
