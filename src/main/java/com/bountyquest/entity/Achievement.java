// Achievement.java
package com.bountyquest.entity;

import com.bountyquest.enums.AchievementType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.Instant;

@Entity
@Table(name = "achievements")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Achievement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(nullable = false, length = 50)
    @Builder.Default
    private String icon = "trophy";

    @Enumerated(EnumType.STRING)
    @Column(name = "achievement_type", nullable = false,
            columnDefinition = "ENUM('POSITIVE','NEGATIVE','GENERAL')")
    private AchievementType achievementType;

    @Column(name = "unlock_condition", nullable = false, columnDefinition = "JSON")
    private String unlockCondition;

    @Column(name = "xp_bonus", nullable = false)
    @Builder.Default
    private Integer xpBonus = 0;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}