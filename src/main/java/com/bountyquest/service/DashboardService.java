package com.bountyquest.service;

import com.bountyquest.dto.achievement.AchievementResponse;
import com.bountyquest.dto.dashboard.DashboardResponse;
import com.bountyquest.dto.dashboard.DashboardResponse.DailyOverviewStats;
import com.bountyquest.dto.player.DailyCalendarCell;
import com.bountyquest.dto.player.XpTransactionResponse;
import com.bountyquest.dto.profile.UserProfileResponse;
import com.bountyquest.dto.quest.QuestOccurrenceResponse;
import com.bountyquest.entity.User;
import com.bountyquest.entity.UserSettings;
import com.bountyquest.entity.XpTransaction;
import com.bountyquest.enums.CheckinStatus;
import com.bountyquest.enums.OccurrenceStatus;
import com.bountyquest.enums.TaskType;
import com.bountyquest.exception.ResourceNotFoundException;
import com.bountyquest.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final UserRepository userRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final XpTransactionRepository xpTransactionRepository;
    private final DailyActivityRepository dailyActivityRepository;
    private final CycleTimeService cycleTimeService;
    private final UserProfileService userProfileService;
    private final QuestOccurrenceService occurrenceService;
    private final StreakService streakService;
    private final AchievementService achievementService;

    @Transactional
    public DashboardResponse getDashboard(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);

        LocalDate today = cycleTimeService.getCurrentCycleDate(
                cycleTimeService.resolveZone(user, settings),
                cycleTimeService.resolveResetTime(settings),
                Instant.now()
        );

        UserProfileResponse player = userProfileService.getProfile(userId);
        List<QuestOccurrenceResponse> todayAll = occurrenceService.getDailyQuests(userId, today);

        List<QuestOccurrenceResponse> positiveQuests = todayAll.stream()
                .filter(q -> q.taskType() == TaskType.POSITIVE && q.status() != OccurrenceStatus.CANCELLED)
                .toList();

        List<QuestOccurrenceResponse> negativeHabits = todayAll.stream()
                .filter(q -> q.taskType() == TaskType.NEGATIVE && q.status() != OccurrenceStatus.CANCELLED)
                .toList();

        int posTotal = positiveQuests.size();
        int posCompleted = (int) positiveQuests.stream().filter(q -> q.status() == OccurrenceStatus.COMPLETED).count();
        int posMissed = (int) positiveQuests.stream().filter(q -> q.status() == OccurrenceStatus.MISSED).count();

        int negTotal = negativeHabits.size();
        int negAvoided = (int) negativeHabits.stream().filter(q -> q.checkinStatus() == CheckinStatus.AVOIDED).count();
        int negPerformed = (int) negativeHabits.stream().filter(q -> q.checkinStatus() == CheckinStatus.PERFORMED).count();

        List<XpTransaction> todayTxs = xpTransactionRepository.findByUserIdAndCycleDate(userId, today);
        int dailyXpEarned = todayTxs.stream().filter(t -> t.getXpAmount() > 0).mapToInt(XpTransaction::getXpAmount).sum();
        int dailyXpDeducted = todayTxs.stream().filter(t -> t.getXpAmount() < 0).mapToInt(t -> Math.abs(t.getXpAmount())).sum();

        double completionPct = posTotal > 0 ? Math.round((posCompleted * 10000.0) / posTotal) / 100.0 : 0.0;

        DailyOverviewStats todayStats = new DailyOverviewStats(
                posTotal, posCompleted, posMissed,
                negTotal, negAvoided, negPerformed,
                dailyXpEarned, dailyXpDeducted, dailyXpEarned - dailyXpDeducted,
                completionPct
        );

        List<QuestOccurrenceResponse> upcomingDeadlines = positiveQuests.stream()
                .filter(q -> (q.status() == OccurrenceStatus.PENDING || q.status() == OccurrenceStatus.IN_PROGRESS)
                        && q.deadlineTime() != null)
                .sorted(Comparator.comparing(QuestOccurrenceResponse::deadlineTime))
                .limit(5)
                .toList();

        List<DailyCalendarCell> weekly = dailyActivityRepository
                .findByUserIdAndActivityDateBetweenOrderByActivityDateAsc(userId, today.minusDays(6), today)
                .stream()
                .map(streakService::toCalendarCell)
                .toList();

        List<DailyCalendarCell> streakCalendar = dailyActivityRepository
                .findByUserIdAndActivityDateBetweenOrderByActivityDateAsc(userId, today.minusDays(29), today)
                .stream()
                .map(streakService::toCalendarCell)
                .toList();

        List<XpTransactionResponse> recentTxs = xpTransactionRepository
                .findTop10ByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::toTxResponse)
                .toList();

        List<AchievementResponse> recentAchievements = achievementService.getUnlockedAchievements(userId)
                .stream()
                .limit(5)
                .toList();

        return new DashboardResponse(
                today,
                player,
                todayStats,
                positiveQuests,
                negativeHabits,
                upcomingDeadlines,
                weekly,
                streakCalendar,
                recentTxs,
                recentAchievements
        );
    }

    @Transactional(readOnly = true)
    public Page<XpTransactionResponse> getXpHistory(Long userId, Pageable pageable) {
        return xpTransactionRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(this::toTxResponse);
    }

    @Transactional(readOnly = true)
    public List<DailyCalendarCell> getMonthlyCalendar(Long userId, YearMonth month) {
        YearMonth target = month != null ? month : YearMonth.now();
        return dailyActivityRepository
                .findByUserIdAndActivityDateBetweenOrderByActivityDateAsc(userId, target.atDay(1), target.atEndOfMonth())
                .stream()
                .map(streakService::toCalendarCell)
                .toList();
    }

    private XpTransactionResponse toTxResponse(XpTransaction tx) {
        return new XpTransactionResponse(
                tx.getId(),
                tx.getTask() != null ? tx.getTask().getId() : null,
                tx.getTask() != null ? tx.getTask().getTitle() : null,
                tx.getOccurrence() != null ? tx.getOccurrence().getId() : null,
                tx.getTransactionType(),
                tx.getXpAmount(),
                tx.getDescription(),
                tx.getCycleDate(),
                tx.getCreatedAt()
        );
    }
}