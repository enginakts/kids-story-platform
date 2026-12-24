package com.kidstory.backend.repository;

import com.kidstory.backend.entity.AccountToken;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountTokenRepository extends JpaRepository<AccountToken, Long> {

    Optional<AccountToken> findByTokenHashAndTokenType(String tokenHash, AccountToken.Type tokenType);

    @Query("select t.createdAt from AccountToken t where t.parent.id = :parentId and t.tokenType = :type and t.createdAt > :since order by t.createdAt desc")
    List<Instant> issuedSince(@Param("parentId") Long parentId, @Param("type") AccountToken.Type type, @Param("since") Instant since);

    /** Yeni bağlantı gönderildiğinde eski kullanılmamış bağlantılar geçersiz olur. */
    @Modifying
    @Query("update AccountToken t set t.usedAt = :now where t.parent.id = :parentId and t.tokenType = :type and t.usedAt is null")
    int invalidateOpen(@Param("parentId") Long parentId, @Param("type") AccountToken.Type type, @Param("now") Instant now);
}
