package com.kidstory.backend.exception;

/** Google ile giriş tamamlanamadı. Mesaj ebeveyne gösterilir; code giriş sayfasının adresinde taşınır. */
public class GoogleSignInException extends RuntimeException {

    public enum Reason {
        FAILED("hata", "Google ile giriş tamamlanamadı. Lütfen yeniden deneyin."),
        UNAVAILABLE("yakinda", "Google ile giriş henüz açılmadı. Şimdilik e-posta ve parolanızla devam edebilirsiniz."),
        CANCELLED("iptal", "Google ile giriş iptal edildi."),
        PASSWORD_REQUIRED("parola", "Bu e-posta adresiyle açılmış bir hesap var. Lütfen e-posta ve parolanızla giriş yapın."),
        SUSPENDED("askida", "Hesabınız askıya alındı. Destek için bizimle iletişime geçin.");

        private final String code;
        private final String message;

        Reason(String code, String message) {
            this.code = code;
            this.message = message;
        }

        public String code() {
            return code;
        }

        public String message() {
            return message;
        }
    }

    private final Reason reason;

    public GoogleSignInException(Reason reason) {
        this(reason, null);
    }

    public GoogleSignInException(Reason reason, Throwable cause) {
        super(reason.message(), cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
