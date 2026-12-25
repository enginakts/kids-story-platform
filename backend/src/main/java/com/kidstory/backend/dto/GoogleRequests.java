package com.kidstory.backend.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Google ile giriş istek ve yanıtları. */
public final class GoogleRequests {

    private GoogleRequests() {
    }

    /** Uygulama Google düğmesini ancak enabled ise gösterir. */
    public record Status(boolean enabled) {
    }

    /** url tarayıcıda açılır; secret uygulamada saklanır ve sonuç alınırken geri gönderilir. */
    public record AppStart(String url, String secret) {
    }

    public record AppFinish(@NotBlank @Size(max = 100) String code, @NotBlank @Size(max = 100) String secret) {
    }

    /** Google ile ilk gelişte, hesap açılmadan önceki onay. */
    public record Consent(@NotBlank(message = "Ad zorunludur") @Size(max = 100, message = "Ad en fazla 100 karakter olabilir") String firstName,
                          @NotBlank(message = "Soyad zorunludur") @Size(max = 100, message = "Soyad en fazla 100 karakter olabilir") String lastName,
                          @AssertTrue(message = "Devam etmek için ebeveyn onayı gereklidir") boolean consent) {
    }
}
