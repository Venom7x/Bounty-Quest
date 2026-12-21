// UserSettings.java
package com.bountyquest.entity;

import com.bountyquest.enums.MissingCheckinPolicy;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.Instant;
import java.time.LocalTime;

@Entity
@Table(name = "user_settings")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UserSettings {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(nullable = false, length = 30)
    @Builder.Default
    private String theme = "DARK_GLASS";

    @Column(nullable = false, length = 64)
    @Builder.Default
    private String timezone = "Asia/Kolkata";

    @Column(name = "daily_goal", nullable = false)
    @Builder.Default
    private Integer dailyGoal = 70;

    @Enumerated(EnumType.STRING)
    @Column(name = "missing_checkin_policy", nullable = false,
            columnDefinition = "ENUM('NO_ACTION','AUTO_AVOIDED','AUTO_PERFORMED','EXCUSED')")
    @Builder.Default
    private MissingCheckinPolicy missingCheckinPolicy = MissingCheckinPolicy.NO_ACTION;

    @Column(name = "strict_negative_streak", nullable = false)
    @Builder.Default
    private Boolean strictNegativeStreak = true;

    @Column(name = "cycle_reset_time", nullable = false)
    @Builder.Default
    private LocalTime cycleResetTime = LocalTime.of(5, 30);

    @Column(name = "notification_enabled", nullable = false)
    @Builder.Default
    private Boolean notificationEnabled = true;

    @Column(name = "sound_enabled", nullable = false)
    @Builder.Default
    private Boolean soundEnabled = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}