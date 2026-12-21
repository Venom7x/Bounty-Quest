// TaskCategoryRepository.java
package com.bountyquest.repository;

import com.bountyquest.entity.TaskCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface TaskCategoryRepository extends JpaRepository<TaskCategory, Long> {
    @Query("SELECT c FROM TaskCategory c WHERE c.user IS NULL OR c.user.id = :userId ORDER BY c.id ASC")
    List<TaskCategory> findAvailableForUser(@Param("userId") Long userId);

    @Query("SELECT c FROM TaskCategory c WHERE c.id = :id AND (c.user IS NULL OR c.user.id = :userId)")
    Optional<TaskCategory> findAccessibleById(@Param("id") Long id, @Param("userId") Long userId);
}