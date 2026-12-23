package com.bountyquest.repository;

import com.bountyquest.entity.QuestOccurrence;
import com.bountyquest.enums.Difficulty;
import com.bountyquest.enums.OccurrenceStatus;
import com.bountyquest.enums.TaskType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface QuestOccurrenceRepository extends JpaRepository<QuestOccurrence, Long> {

    Optional<QuestOccurrence> findByTaskIdAndScheduledDate(Long taskId, LocalDate scheduledDate);

    @Query("""
    SELECT o FROM QuestOccurrence o
    JOIN FETCH o.task t
    JOIN FETCH t.category
    WHERE o.user.id = :userId
      AND o.scheduledDate BETWEEN :startDate AND :endDate
    ORDER BY o.scheduledDate ASC, t.taskType ASC, o.id ASC
    """)
    List<QuestOccurrence> findByUserIdAndDateRangeWithTask(
            @Param("userId") Long userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    Optional<QuestOccurrence> findByIdAndUserId(Long id, Long userId);

    boolean existsByTaskIdAndScheduledDate(Long taskId, LocalDate scheduledDate);

    @Query("""
        SELECT o FROM QuestOccurrence o
        JOIN FETCH o.task t
        JOIN FETCH t.category
        WHERE o.user.id = :userId AND o.scheduledDate = :date
        ORDER BY t.taskType ASC, t.priority DESC, o.id ASC
        """)
    List<QuestOccurrence> findByUserIdAndDateWithTask(@Param("userId") Long userId, @Param("date") LocalDate date);

    @Query("""
        SELECT o FROM QuestOccurrence o
        JOIN FETCH o.task t
        WHERE o.user.id = :userId
          AND o.scheduledDate = :date
          AND t.taskType = :taskType
        """)
    List<QuestOccurrence> findByUserIdAndDateAndTaskType(
            @Param("userId") Long userId,
            @Param("date") LocalDate date,
            @Param("taskType") TaskType taskType
    );

    @Query("""
        SELECT COUNT(o) FROM QuestOccurrence o
        WHERE o.user.id = :userId
          AND o.task.taskType = 'POSITIVE'
          AND o.status = 'COMPLETED'
        """)
    long countCompletedPositiveByUser(@Param("userId") Long userId);

    @Query("""
        SELECT COUNT(o) FROM QuestOccurrence o
        WHERE o.user.id = :userId
          AND o.task.taskType = 'POSITIVE'
          AND o.status = 'COMPLETED'
          AND o.task.difficulty IN :difficulties
        """)
    long countCompletedPositiveByDifficulty(
            @Param("userId") Long userId,
            @Param("difficulties") List<Difficulty> difficulties
    );

    List<QuestOccurrence> findByUserIdAndTaskIdAndStatusIn(Long userId, Long taskId, List<OccurrenceStatus> statuses);

    @Query("SELECT MIN(o.scheduledDate) FROM QuestOccurrence o WHERE o.user.id = :userId")
    Optional<LocalDate> findEarliestScheduledDateByUserId(@Param("userId") Long userId);
}