package com.bountyquest.dto.player;

import java.time.LocalDate;

public record DailyCalendarCell(
        LocalDate date,
        int positiveTotal,
        int positiveCompleted,
        int positiveMissed,
        int negativeTotal,
        int negativeAvoided,
        int negativePerformed,
        int xpEarned,
        int xpLost,
        int netXp,
        boolean successfulDay
) {
}
