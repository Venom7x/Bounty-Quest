package com.bountyquest.repository;

import com.bountyquest.entity.DailyProcessingLog;
import com.bountyquest.enums.ProcessingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DailyProcessingLogRepository extends JpaRepository<DailyProcessingLog, Long> {
    Optional<DailyProcessingLog> findByUserIdAndCycleDate(Long userId, LocalDate cycleDate);

    boolean existsByUserIdAndCycleDateAndProcessingStatus(
            Long userId, LocalDate cycleDate, ProcessingStatus status
    );

    Optional<DailyProcessingLog> findTopByUserIdAndProcessingStatusOrderByCycleDateDesc(
            Long userId, ProcessingStatus status
    );

    //List<DailyProcessingLog> findByProcessingStatusOrderByCycleDateAsc(ProcessingStatus status);

    @Query("""
    SELECT l FROM DailyProcessingLog l
    JOIN FETCH l.user
    WHERE l.processingStatus = :status
    ORDER BY l.cycleDate ASC
    """)
    List<DailyProcessingLog> findByProcessingStatusWithUserOrderByCycleDateAsc(
            @Param("status") ProcessingStatus status
    );
}