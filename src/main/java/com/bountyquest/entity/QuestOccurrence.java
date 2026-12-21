// QuestOccurrence.java
package com.bountyquest.entity;

import com.bountyquest.enums.OccurrenceStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "quest_occurrences")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class QuestOccurrence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false)
    private Task task;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "scheduled_date", nullable = false)
    private LocalDate scheduledDate;

    @Column(name = "cycle_start_at", nullable = false)
    private Instant cycleStartAt;

    @Column(name = "cycle_end_at", nullable = false)
    private Instant cycleEndAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false,
            columnDefinition = "ENUM('PENDING','IN_PROGRESS','COMPLETED','MISSED','CANCELLED','RESOLVED')")
    @Builder.Default
    private OccurrenceStatus status = OccurrenceStatus.PENDING;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "xp_awarded", nullable = false)
    @Builder.Default
    private Integer xpAwarded = 0;

    @Column(name = "xp_deducted", nullable = false)
    @Builder.Default
    private Integer xpDeducted = 0;

    @Column(name = "processed_at")
    private Instant processedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}