package com.bountyquest.dto.analytics;

import java.time.LocalDate;
import java.util.List;

public record HabitAnalyticsResponse(
        LocalDate startDate,
        LocalDate endDate,
        int totalAvoided,
        int totalPerformed,
        double overallAvoidanceRate,
        String mostFrequentlyPerformedHabit,
        int mostPerformedCount,
        String bestAvoidanceStreakHabit,
        int bestAvoidanceStreakDays,
        List<HabitBreakdownItem> perHabitBreakdown,
        List<AnalyticsPoint> trend
) {
    public record HabitBreakdownItem(
            Long taskId,
            String habitName,
            int avoidedCount,
            int performedCount,
            int currentAvoidanceStreak,
            int longestAvoidanceStreak,
            double avoidanceRate
    ) {
    }
}
