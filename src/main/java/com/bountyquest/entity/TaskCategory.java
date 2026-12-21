// TaskCategory.java
package com.bountyquest.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.Instant;

@Entity
@Table(name = "task_categories")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TaskCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user; // NULL for system categories

    @Column(nullable = false, length = 60)
    private String name;

    @Column(length = 255)
    private String description;

    @Column(nullable = false, length = 50)
    @Builder.Default
    private String icon = "sparkles";

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String color = "#8B5CF6";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}