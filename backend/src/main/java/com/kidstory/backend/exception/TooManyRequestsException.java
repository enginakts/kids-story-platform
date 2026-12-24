package com.kidstory.backend.exception;

import lombok.Getter;

import java.time.Duration;

/** Aynı işlem çok sık istendi; mesaj ne zaman yeniden denenebileceğini söyler. */
@Getter
public class TooManyRequestsException extends RuntimeException {

    private final Duration retryAfter;

    public TooManyRequestsException(String message, Duration retryAfter) {
        super(message);
        this.retryAfter = retryAfter;
    }
}
