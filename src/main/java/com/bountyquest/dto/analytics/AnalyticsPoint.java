package com.bountyquest.dto.analytics;

public record AnalyticsPoint(
        String label,
        int positiveTotal,
        int positiveCompleted,
        int positiveMissed,
        int negativeTotal,
        int negativeAvoided,
        int negativePerformed,
        int xpEarned,
        int xpLost,
        int netXp,
        double completionRate,
        double avoidanceRate
) {}

