package com.bountyquest.repository;

import com.bountyquest.entity.XpTransaction;
import com.bountyquest.enums.TransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface XpTransactionRepository extends JpaRepository<XpTransaction, Long> {
    boolean existsByIdempotencyKey(String idempotencyKey);
    List<XpTransaction> findTop10ByUserIdOrderByCreatedAtDesc(Long userId);

    List<XpTransaction> findByUserIdAndCycleDate(Long userId, LocalDate cycleDate);
    Page<XpTransaction> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<XpTransaction> findTopByOccurrenceIdAndTransactionTypeInOrderByCreatedAtDesc(
            Long occurrenceId, List<TransactionType> types
    );

    @Query("""
        SELECT t.transactionType, COALESCE(SUM(t.xpAmount), 0)
        FROM XpTransaction t
        WHERE t.user.id = :userId
          AND t.cycleDate BETWEEN :startDate AND :endDate
        GROUP BY t.transactionType
        """)
    List<Object[]> sumXpByTypeInDateRange(
            @Param("userId") Long userId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );
}