// UserAchievementRepository.java
package com.bountyquest.repository;

import com.bountyquest.entity.UserAchievement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Set;

public interface UserAchievementRepository extends JpaRepository<UserAchievement, Long> {
    boolean existsByUserIdAndAchievementId(Long userId, Long achievementId);

    @Query("SELECT ua.achievement.id FROM UserAchievement ua WHERE ua.user.id = :userId")
    Set<Long> findUnlockedAchievementIdsByUserId(@Param("userId") Long userId);

    @Query("""
        SELECT ua FROM UserAchievement ua
        JOIN FETCH ua.achievement
        WHERE ua.user.id = :userId
        ORDER BY ua.unlockedAt DESC
        """)
    List<UserAchievement> findAllUnlockedWithDetails(@Param("userId") Long userId);
}