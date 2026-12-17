package com.kidstory.backend.repository;

import com.kidstory.backend.entity.BillingContact;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillingContactRepository extends JpaRepository<BillingContact, Long> {
}
