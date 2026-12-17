package com.kidstory.backend.repository;

import com.kidstory.backend.entity.PaymentEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentEventRepository extends JpaRepository<PaymentEvent, Long> {

    boolean existsByOrderIdAndTypeAndDetail(Long orderId, PaymentEvent.Type type, String detail);
}
