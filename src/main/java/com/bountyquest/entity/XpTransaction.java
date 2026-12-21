// XpTransaction.java
package com.bountyquest.entity;

import com.bountyquest.enums.TransactionType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "xp_transactions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class XpTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "task_id")
    private Task task;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "occurrence_id")
    private QuestOccurrence occurrence;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false,
            columnDefinition = "ENUM('POSITIVE_QUEST_REWARD','POSITIVE_QUEST_PENALTY','NEGATIVE_QUEST_REWARD','NEGATIVE_QUEST_PENALTY','ACHIEVEMENT_REWARD','BONUS_REWARD','MANUAL_ADJUSTMENT','REVERSAL')")
    private TransactionType transactionType;

    @Column(name = "xp_amount", nullable = false)
    private Integer xpAmount;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 120)
    private String idempotencyKey;

    @Column(name = "cycle_date")
    private LocalDate cycleDate;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}