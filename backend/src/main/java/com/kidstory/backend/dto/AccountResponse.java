package com.kidstory.backend.dto;

import java.time.Instant;

/**
 * Mobil ana sayfa ve profil: hesap bilgisi, kullanım ve kalan krediler. purchasesAvailable: uygulamada kredi satın alma açık mı.
 * packagesVisible: paketler ekranında gösterilecek paket var mı (satış açılmadan önce "Yakında" olarak da görünürler).
 * planUntil: geçerli planın bitiş günü ("24 Mart 2027"), plan yoksa null. planNotice: plan bitmek üzereyse uyarı, değilse null.
 * discoverAds: Keşfet'te reklam gösterilir mi (yalnızca Gelişmiş Paket'te gösterilmez).
 * hasPassword: false ise hesap Google ile açılmıştır; parola ve silme ekranları parola sormaz.
 */
public record AccountResponse(String firstName, String lastName, String email, boolean emailVerified, Instant memberSince,
                              long children, long stories, int storyCredits, int interactiveCredits, boolean purchasesAvailable,
                              boolean packagesVisible, String planUntil, String planNotice, boolean discoverAds,
                              boolean hasPassword) {
}
