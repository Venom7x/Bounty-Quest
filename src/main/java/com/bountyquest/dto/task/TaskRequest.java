package com.bountyquest.dto.task;

public record TaskRequest(
        @NotNull(message = "Category is required") Long categoryId,
        @NotBlank(message = "Title is required") @Size(max = 150) String title,
        String description,
        @NotNull(message = "Task type is required") TaskType taskType,
        Priority priority,
        Difficulty difficulty,
        @NotNull(message = "Frequency is required") Frequency frequency,
        @Positive(message = "Estimated minutes must be positive") Integer estimatedMinutes,
        @NotNull @Min(0) @Max(5000) Integer xpReward,
        @NotNull @Min(0) @Max(5000) Integer xpPenalty,
        @DecimalMin("0.00") @DecimalMax("1.00") BigDecimal lateRewardMultiplier,
        @NotNull(message = "Start date is required") LocalDate startDate,
        LocalDate endDate,
        LocalTime deadlineTime,
        LocalTime reminderTime,
        Boolean isActive
) {
}
