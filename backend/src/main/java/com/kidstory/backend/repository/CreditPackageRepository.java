package com.kidstory.backend.repository;

import com.kidstory.backend.entity.CreditPackage;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreditPackageRepository extends JpaRepository<CreditPackage, Long> {

    Optional<CreditPackage> findByCodeAndActiveTrue(String code);

    List<CreditPackage> findByActiveTrueOrderBySortOrder();

    List<CreditPackage> findByCodeInOrderBySortOrder(Collection<String> codes);
}
