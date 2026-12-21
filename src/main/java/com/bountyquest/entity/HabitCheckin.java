// HabitCheckin.java
package com.bountyquest.entity;

import com.bountyquest.enums.CheckinStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.Instant;

@Entity
@Table(name = "habit_checkins")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HabitCheckin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "occurrence_id", nullable = false, unique = true)
    private QuestOccurrence occurrence;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "checkin_status", nullable = false,
            columnDefinition = "ENUM('AVOIDED','PERFORMED','PENDING','EXCUSED')")
    @Builder.Default
    private CheckinStatus checkinStatus = CheckinStatus.PENDING;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "revision_count", nullable = false)
    @Builder.Default
    private Integer revisionCount = 0;

    @Column(name = "checked_at")
    private Instant checkedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}