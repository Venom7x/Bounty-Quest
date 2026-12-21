package com.bountyquest.dto.quest;

import com.bountyquest.enums.Difficulty;
import com.bountyquest.enums.Priority;

import java.time.LocalDate;
import java.time.LocalTime;

public record QuestOccurrenceResponse(
        Long occurrenceId,
        Long taskId,
        String title,
        String description,
        TaskType taskType,
        String categoryName,
        String categoryIcon,
        String categoryColor,
        Priority priority,
        Difficulty difficulty,
        Frequency frequency,
        Integer estimatedMinutes,
        Integer xpReward,
        Integer xpPenalty,
        LocalDate scheduledDate,
        LocalTime deadlineTime,
        Instant cycleStartAt,
        Instant cycleEndAt,
        OccurrenceStatus status,
        Instant completedAt,
        Integer xpAwarded,
        Integer xpDeducted,
        // Populated for NEGATIVE habit occurrences
        Long habitCheckinId,
        CheckinStatus checkinStatus,
        String checkinNotes,
        Instant checkedAt
) {
}
