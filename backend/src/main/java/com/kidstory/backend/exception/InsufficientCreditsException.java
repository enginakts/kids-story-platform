package com.kidstory.backend.exception;

public class InsufficientCreditsException extends PlanLimitException {

    public InsufficientCreditsException() {
        super("NO_CREDITS", "Masal krediniz kalmadı. Yeni masal için bir kredi paketi seçebilirsiniz.");
    }
}
