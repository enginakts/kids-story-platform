package com.kidstory.backend.dto;

/** Keşfet'te paylaşma: showRealName true ise çocuğun adı gizlenmez. Verilmezse ad gizlenir. */
public record StoryShareRequest(boolean showRealName) {
}
