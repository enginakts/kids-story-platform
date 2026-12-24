package com.kidstory.backend.dto;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

/** BCrypt en çok 72 bayt işler; Türkçe harfler 2, emojiler 4 bayt tutar. Karakter sınırı tek başına yetmez. */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PasswordBytes.Validator.class)
public @interface PasswordBytes {

    int MAX = 72;
    String MESSAGE = "Parola çok uzun. Türkçe harfler ve emojiler birden fazla karakter yer tutar; daha kısa bir parola seçin.";

    String message() default MESSAGE;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<PasswordBytes, String> {
        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            // 72 karakteri aşan parolayı @Size söyler; aynı alan için iki mesaj çıkmasın
            return value == null || value.length() > MAX || fits(value);
        }

        public static boolean fits(String password) {
            return password.getBytes(StandardCharsets.UTF_8).length <= MAX;
        }
    }
}
