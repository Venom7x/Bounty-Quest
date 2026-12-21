package com.bountyquest.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.time.Instant;

@Entity
@Table(name = "level_requirements")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class LevelRequirement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Integer level;

    @Column(name = "required_xp", nullable = false)
    private Integer requiredXp;

    @Column(name = "cumulative_xp_start", nullable = false)
    private Long cumulativeXpStart;

    @Column(name = "rank_name", nullable = false, length = 50)
    private String rankName;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}