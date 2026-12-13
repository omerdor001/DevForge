package com.devforge.account.infra;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.devforge.account.domain.AccountToken;
import com.devforge.account.domain.AccountToken.Purpose;

public interface AccountTokenRepository extends JpaRepository<AccountToken, UUID> {

    Optional<AccountToken> findByTokenHashAndPurpose(String tokenHash, Purpose purpose);

    /** A new token replaces older ones of the same purpose, so only the latest link works. */
    @Modifying
    @Query("delete from AccountToken t where t.userId = :userId and t.purpose = :purpose")
    int deleteByUserIdAndPurpose(@Param("userId") UUID userId, @Param("purpose") Purpose purpose);
}
