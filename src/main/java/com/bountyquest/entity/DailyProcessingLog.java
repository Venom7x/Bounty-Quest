// DailyProcessingLog.java
package com.bountyquest.entity;

import com.bountyquest.enums.ProcessingStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "daily_processing_logs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class DailyProcessingLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "cycle_date", nullable = false)
    private LocalDate cycleDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "processing_status", nullable = false,
            columnDefinition = "ENUM('IN_PROGRESS','COMPLETED','FAILED')")
    @Builder.Default
    private ProcessingStatus processingStatus = ProcessingStatus.IN_PROGRESS;

    @Column(name = "positive_quests_processed", nullable = false)
    @Builder.Default
    private Integer positiveQuestsProcessed = 0;

    @Column(name = "negative_quests_processed", nullable = false)
    @Builder.Default
    private Integer negativeQuestsProcessed = 0;

    @Column(name = "total_xp_earned", nullable = false)
    @Builder.Default
    private Integer totalXpEarned = 0;

    @Column(name = "total_xp_lost", nullable = false)
    @Builder.Default
    private Integer totalXpLost = 0;

    @CreationTimestamp
    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;
}