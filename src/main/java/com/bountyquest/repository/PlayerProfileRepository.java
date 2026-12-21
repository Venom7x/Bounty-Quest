// PlayerProfileRepository.java
package com.bountyquest.repository;

import com.bountyquest.entity.PlayerProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface PlayerProfileRepository extends JpaRepository<PlayerProfile, Long> {
    Optional<PlayerProfile> findByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PlayerProfile p WHERE p.user.id = :userId")
    Optional<PlayerProfile> findByUserIdForUpdate(@Param("userId") Long userId);
}
