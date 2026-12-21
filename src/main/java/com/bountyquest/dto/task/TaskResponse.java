package com.bountyquest.dto.task;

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
