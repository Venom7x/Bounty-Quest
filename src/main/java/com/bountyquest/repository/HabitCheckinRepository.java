package com.bountyquest.repository;

import com.bountyquest.entity.HabitCheckin;
import com.bountyquest.enums.CheckinStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HabitCheckinRepository extends JpaRepository<HabitCheckin, Long> {

    Optional<HabitCheckin> findByOccurrenceIdAndUserId(Long occurrenceId, Long userId);
    Optional<HabitCheckin> findByIdAndUserId(Long id, Long userId);

    @Query("""
        SELECT hc FROM HabitCheckin hc
        JOIN FETCH hc.occurrence o
        JOIN FETCH o.task t
        WHERE hc.user.id = :userId AND o.scheduledDate = :date
        """)
    List<HabitCheckin> findByUserIdAndDate(@Param("userId") Long userId, @Param("date") LocalDate date);

    @Query("""
        SELECT hc FROM HabitCheckin hc
        JOIN FETCH hc.occurrence o
        WHERE hc.user.id = :userId AND o.task.id = :taskId
        ORDER BY o.scheduledDate DESC
        """)
    List<HabitCheckin> findHistoryByUserIdAndTaskId(@Param("userId") Long userId, @Param("taskId") Long taskId);

    long countByUserIdAndCheckinStatus(Long userId, CheckinStatus status);


    @Query("""
    SELECT hc FROM HabitCheckin hc
    JOIN FETCH hc.occurrence o
    JOIN FETCH o.task t
    WHERE hc.user.id = :userId
    ORDER BY t.id ASC, o.scheduledDate ASC
    """)
    List<HabitCheckin> findAllByUserIdOrderedByTaskAndDate(@Param("userId") Long userId);

    @Query("""
    SELECT hc FROM HabitCheckin hc
    JOIN FETCH hc.occurrence o
    JOIN FETCH o.task t
    WHERE hc.user.id = :userId
      AND o.scheduledDate BETWEEN :startDate AND :endDate
    ORDER BY o.scheduledDate ASC
    """)
    List<HabitCheckin> findByUserIdAndDateRange(
            @Param("userId") Long userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );
}