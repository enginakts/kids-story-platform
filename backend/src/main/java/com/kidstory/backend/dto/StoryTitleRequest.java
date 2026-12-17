package com.kidstory.backend.dto;

/** Masal başlığı. Kaydederken isteğe bağlıdır; kurallar StoryService.validTitle içindedir. */
public record StoryTitleRequest(String title) {
}
