package com.kidstory.backend.dto;

/** Masal bildirimi: neden (INAPPROPRIATE, SCARY, IMAGE, OTHER) ve isteğe bağlı not (en fazla 500 karakter). */
public record StoryReportRequest(String reason, String note) {
}
