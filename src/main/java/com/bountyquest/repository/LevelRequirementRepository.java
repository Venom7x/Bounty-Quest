// LevelRequirementRepository.java
package com.bountyquest.repository;

import com.bountyquest.entity.LevelRequirement;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface LevelRequirementRepository extends JpaRepository<LevelRequirement, Long> {
    Optional<LevelRequirement> findByLevel(Integer level);
    Optional<LevelRequirement> findTopByCumulativeXpStartLessThanEqualOrderByLevelDesc(Long xpBalance);
    Optional<LevelRequirement> findTopByOrderByLevelDesc();
}