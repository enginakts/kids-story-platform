package com.kidstory.backend.exception;

/** Ebeveynin planı bu işleme yetmiyor; web krediler sayfasına yönlendirir, mobil "code" ile krediler ekranını açar. */
public class PlanLimitException extends ConflictException {

    private final String code;

    public PlanLimitException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
