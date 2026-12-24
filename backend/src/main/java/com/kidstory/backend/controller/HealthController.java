package com.kidstory.backend.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Barındırma ortamının yokladığı adres: uygulama ayakta ve veritabanına ulaşıyorsa 200. Ayrıntı vermez. */
@Slf4j
@RestController
@RequiredArgsConstructor
public class HealthController {

    private final JdbcTemplate jdbc;

    @GetMapping("/health")
    ResponseEntity<Map<String, String>> health() {
        boolean up;
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            up = true;
        } catch (RuntimeException e) {
            log.error("Sağlık denetimi: veritabanına ulaşılamıyor", e);
            up = false;
        }
        return ResponseEntity.status(up ? 200 : 503).cacheControl(CacheControl.noStore()).body(Map.of("status", up ? "UP" : "DOWN"));
    }
}
