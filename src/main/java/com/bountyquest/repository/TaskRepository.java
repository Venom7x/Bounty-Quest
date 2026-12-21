// TaskRepository.java
package com.bountyquest.repository;

import com.bountyquest.entity.Task;
import com.bountyquest.enums.Frequency;
import com.bountyquest.enums.TaskType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TaskRepository extends JpaRepository<Task, Long> {
    List<Task> findByUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long userId);

    List<Task> findByUserIdAndTaskTypeAndDeletedAtIsNullOrderByCreatedAtDesc(Long userId, TaskType taskType);

    Optional<Task> findByIdAndUserIdAndDeletedAtIsNull(Long id, Long userId);

    @Query("""
        SELECT t FROM Task t
        WHERE t.user.id = :userId
          AND t.isActive = true
          AND t.deletedAt IS NULL
          AND t.frequency IN :frequencies
          AND t.startDate <= :cycleDate
          AND (t.endDate IS NULL OR t.endDate >= :cycleDate)
        """)
    List<Task> findActiveRecurringTasksForDate(
            @Param("userId") Long userId,
            @Param("frequencies") List<Frequency> frequencies,
            @Param("cycleDate") LocalDate cycleDate
    );
}