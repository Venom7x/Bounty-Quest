package com.bountyquest.dto.habit;

public record HabitActionResponse(
        com.bountyquest.dto.habit.HabitCheckinResponse checkin,
        XpMutationResult xpResult
) {
}
