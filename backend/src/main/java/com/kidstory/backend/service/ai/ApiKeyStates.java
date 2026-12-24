package com.kidstory.backend.service.ai;

import java.time.Duration;

/** Anahtar durumlarının saklandığı yer (V22 api_key_states). Birim testlerinde ALWAYS: her anahtar açık, kayıt yok. */
public interface ApiKeyStates {

    /** Anahtar şu an kullanılabilir mi (yönetici kapatmamış, otomatik kapanmışsa yeniden açılma vakti gelmiş). */
    boolean usable(String service, int slot);

    /** Bir çağrı denemesi yapıldı (bugünkü kullanım sayacı). */
    void used(String service, int slot);

    /** Kota/yetki hatası: anahtarı otomatik kapat. rest doluysa yalnızca o süre dinlenir (dakikalık sınır), null ise kota yenilenene kadar. */
    void autoDisable(String service, int slot, int status, String reason, Duration rest);

    /** En son kullanılan anahtarın sırası; bilinmiyorsa 0. */
    default int current(String service) {
        return 0;
    }

    /** Servisin açık anahtarı kalmadı (hepsinin kotası doldu ya da kapalı). */
    default void exhausted(String service, String reason) {
    }

    ApiKeyStates ALWAYS = new ApiKeyStates() {
        @Override
        public boolean usable(String service, int slot) {
            return true;
        }

        @Override
        public void used(String service, int slot) {
        }

        @Override
        public void autoDisable(String service, int slot, int status, String reason, Duration rest) {
        }
    };
}
