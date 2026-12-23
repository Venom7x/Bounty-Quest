package com.bountyquest.dto.analytics;

import java.time.LocalDate;
import java.util.List;

public record XpAnalyticsResponse(
        LocalDate startDate,
        LocalDate endDate,
        long totalXpEarned,
        long totalXpLost,
        long netXp,
        long xpFromPositiveQuests,
        long xpFromAvoidingNegativeHabits,
        long xpFromAchievementsAndBonuses,
        long xpLostFromMissedPositiveQuests,
        long xpLostFromPerformingNegativeHabits,
        List<AnalyticsPoint> dailyXpSeries
) {
}
