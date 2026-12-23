package com.bountyquest.dto.player;

import java.util.List;

public record StreakSummaryResponse(
        int currentStreak,
        int longestStreak,
        double positiveCompletionRate,
        double negativeAvoidanceRate,
        double weeklyConsistencyScore,
        List<DailyCalendarCell> recentCalendar
) {
}
