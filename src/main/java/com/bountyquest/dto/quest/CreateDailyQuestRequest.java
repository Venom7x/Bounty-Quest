// CreateDailyQuestRequest.java (com.bountyquest.dto.quest)
package com.bountyquest.dto.quest;

import com.bountyquest.enums.Difficulty;
import com.bountyquest.enums.Priority;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalTime;

public record CreateDailyQuestRequest(
        @NotNull Long categoryId,
        @NotBlank @Size(max = 150) String title,
        String description,
        Priority priority,
        Difficulty difficulty,
        @Positive Integer estimatedMinutes,
        @NotNull @Min(0) @Max(5000) Integer xpReward,
        @NotNull @Min(0) @Max(5000) Integer xpPenalty,
        LocalDate scheduledDate,
        LocalTime deadlineTime
) {}
