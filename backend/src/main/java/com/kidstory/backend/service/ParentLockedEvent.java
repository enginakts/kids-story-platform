package com.kidstory.backend.service;

/** Art arda hatalı parola denemesiyle hesap geçici olarak kilitlendi. E-posta kayıtlı olmayabilir. */
public record ParentLockedEvent(String email) {
}
