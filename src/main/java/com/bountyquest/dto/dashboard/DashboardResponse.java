package com.bountyquest.dto.dashboard;

import com.bountyquest.dto.achievement.AchievementResponse;
import com.bountyquest.dto.player.DailyCalendarCell;
import com.bountyquest.dto.player.XpTransactionResponse;
import com.bountyquest.dto.profile.UserProfileResponse;
import com.bountyquest.dto.quest.QuestOccurrenceResponse;

import java.time.LocalDate;
import java.util.List;

public record DashboardResponse(
        LocalDate currentCycleDate,
        UserProfileResponse player,
        DailyOverviewStats todayStats,
        List<QuestOccurrenceResponse> positiveQuests,
        List<QuestOccurrenceResponse> negativeHabits,
        List<QuestOccurrenceResponse> upcomingDeadlines,
        List<DailyCalendarCell> weeklyProductivity,
        List<DailyCalendarCell> streakCalendar,
        List<XpTransactionResponse> recentTransactions,
        List<AchievementResponse> recentAchievements
) {
    public record DailyOverviewStats(
            int totalPositiveQuests,
            int completedPositiveQuests,
            int missedPositiveQuests,
            int totalNegativeHabits,
            int avoidedNegativeHabits,
            int performedNegativeHabits,
            int dailyXpEarned,
            int dailyXpDeducted,
            int netXpChange,
            double todayCompletionPercent
    ) {}
}