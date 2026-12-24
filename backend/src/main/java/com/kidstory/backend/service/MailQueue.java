package com.kidstory.backend.service;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * İsteği bekletmeden e-posta gönderir. Parola sıfırlama isteğinde yanıt süresi hesabın kayıtlı olup olmadığını
 * ele vermesin diye hesap araması da burada yapılır.
 */
@Slf4j
@Component
class MailQueue {

    private final ThreadPoolExecutor executor;

    MailQueue(@Value("${app.mail.async:true}") boolean async) {
        this.executor = async ? new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(500),
                Thread.ofPlatform().name("mail-", 0).factory()) : null;
    }

    void submit(Runnable task) {
        Runnable safe = () -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                log.warn("Arka plandaki e-posta işi başarısız: {}", e.toString());
            }
        };
        if (executor == null) {
            safe.run();
            return;
        }
        try {
            executor.execute(safe);
        } catch (RejectedExecutionException e) {
            log.warn("E-posta kuyruğu dolu; istek atlandı");
        }
    }

    @PreDestroy
    void stop() throws InterruptedException {
        if (executor != null) {
            executor.shutdown();
            executor.awaitTermination(20, TimeUnit.SECONDS);
        }
    }
}
