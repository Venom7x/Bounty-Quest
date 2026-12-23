package com.bountyquest.dto.habit;

import com.bountyquest.dto.xp.XpMutationResult;

public record HabitActionResponse(
        com.bountyquest.dto.habit.HabitCheckinResponse checkin,
        XpMutationResult xpResult
) {
}
