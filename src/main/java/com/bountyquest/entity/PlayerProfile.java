// PlayerProfile.java
package com.bountyquest.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.Instant;

@Entity
@Table(name = "player_profiles")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class PlayerProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "current_level", nullable = false)
    @Builder.Default
    private Integer currentLevel = 1;

    @Column(name = "xp_balance", nullable = false)
    @Builder.Default
    private Long xpBalance = 0L;

    @Column(name = "lifetime_xp_earned", nullable = false)
    @Builder.Default
    private Long lifetimeXpEarned = 0L;

    @Column(name = "lifetime_xp_lost", nullable = false)
    @Builder.Default
    private Long lifetimeXpLost = 0L;

    @Column(name = "current_streak", nullable = false)
    @Builder.Default
    private Integer currentStreak = 0;

    @Column(name = "longest_streak", nullable = false)
    @Builder.Default
    private Integer longestStreak = 0;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}