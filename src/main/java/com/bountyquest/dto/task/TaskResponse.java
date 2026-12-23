package com.bountyquest.dto.task;

import com.bountyquest.enums.Difficulty;
import com.bountyquest.enums.Frequency;
import com.bountyquest.enums.Priority;
import com.bountyquest.enums.TaskType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record TaskResponse(
        Long id,
        Long categoryId,
        String categoryName,
        String categoryIcon,
        String categoryColor,
        String title,
        String description,
        TaskType taskType,
        Priority priority,
        Difficulty difficulty,
        Frequency frequency,
        Integer estimatedMinutes,
        Integer xpReward,
        Integer xpPenalty,
        BigDecimal lateRewardMultiplier,
        LocalDate startDate,
        LocalDate endDate,
        LocalTime deadlineTime,
        LocalTime reminderTime,
        Boolean isActive,
        Instant createdAt
) {
}
