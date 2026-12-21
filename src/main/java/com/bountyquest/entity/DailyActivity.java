// DailyActivity.java
package com.bountyquest.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "daily_activity")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class DailyActivity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "activity_date", nullable = false)
    private LocalDate activityDate;

    @Column(name = "positive_total", nullable = false)
    @Builder.Default
    private Integer positiveTotal = 0;

    @Column(name = "positive_completed", nullable = false)
    @Builder.Default
    private Integer positiveCompleted = 0;

    @Column(name = "positive_missed", nullable = false)
    @Builder.Default
    private Integer positiveMissed = 0;

    @Column(name = "negative_total", nullable = false)
    @Builder.Default
    private Integer negativeTotal = 0;

    @Column(name = "negative_avoided", nullable = false)
    @Builder.Default
    private Integer negativeAvoided = 0;

    @Column(name = "negative_performed", nullable = false)
    @Builder.Default
    private Integer negativePerformed = 0;

    @Column(name = "xp_earned", nullable = false)
    @Builder.Default
    private Integer xpEarned = 0;

    @Column(name = "xp_lost", nullable = false)
    @Builder.Default
    private Integer xpLost = 0;

    @Column(name = "net_xp", nullable = false)
    @Builder.Default
    private Integer netXp = 0;

    @Column(name = "is_successful_day", nullable = false)
    @Builder.Default
    private Boolean isSuccessfulDay = false;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}