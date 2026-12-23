package com.bountyquest.dto.player;

import com.bountyquest.enums.TransactionType;
import java.time.Instant;
import java.time.LocalDate;

public record XpTransactionResponse(
        Long id,
        Long taskId,
        String taskTitle,
        Long occurrenceId,
        TransactionType transactionType,
        Integer xpAmount,
        String description,
        LocalDate cycleDate,
        Instant createdAt
) {}
