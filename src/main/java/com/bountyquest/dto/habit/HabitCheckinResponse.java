package com.bountyquest.dto.habit;

import com.bountyquest.enums.CheckinStatus;
import com.bountyquest.enums.Difficulty;

import java.time.Instant;
import java.time.LocalDate;

public record HabitCheckinResponse(
        Long checkinId,
        Long occurrenceId,
        Long taskId,
        String habitName,
        Difficulty difficulty,
        Integer xpReward,
        Integer xpPenalty,
        LocalDate scheduledDate,
        CheckinStatus checkinStatus,
        String notes,
        Integer revisionCount,
        Instant checkedAt,
        Integer xpAwarded,
        Integer xpDeducted
) {
}
