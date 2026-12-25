package com.kidstory.backend.repository;

import com.kidstory.backend.entity.Parent;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ParentRepository extends JpaRepository<Parent, Long> {

    @EntityGraph(attributePaths = "role")
    Optional<Parent> findByEmail(String email);

    Optional<Parent> findByGoogleSubject(String googleSubject);

    boolean existsByEmail(String email);

    /** Aynı anda gelen iki "çocuk ekle" isteği plan sınırını aşamasın diye hesabı kilitler. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Parent p WHERE p.id = :id")
    Optional<Parent> lock(@Param("id") Long id);
}
