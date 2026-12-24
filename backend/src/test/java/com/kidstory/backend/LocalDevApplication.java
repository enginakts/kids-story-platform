package com.kidstory.backend;

import org.springframework.boot.SpringApplication;

/** Docker olmadan yerel çalıştırma: ./mvnw spring-boot:test-run */
public class LocalDevApplication {

    public static void main(String[] args) {
        System.setProperty("app.devdb.dir", ".devdb");
        if (System.getProperty("spring.profiles.active") == null && System.getenv("SPRING_PROFILES_ACTIVE") == null) {
            System.setProperty("spring.profiles.active", "dev");
        }
        SpringApplication.from(BackendApplication::main).with(EmbeddedPostgresConfig.class).run(args);
    }
}
