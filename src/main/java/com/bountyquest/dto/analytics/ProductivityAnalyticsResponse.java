package com.bountyquest.dto.analytics;

import java.time.LocalDate;
import java.util.List;

public record ProductivityAnalyticsResponse(
        LocalDate startDate,
        LocalDate endDate,
        double completionRate,
        int totalPositiveCompleted,
        int totalPositiveMissed,
        int totalNegativeAvoided,
        int totalNegativePerformed,
        int totalXpEarned,
        int totalXpLost,
        int netXp,
        List<AnalyticsPoint> timeline
) {
}
