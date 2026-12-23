package com.bountyquest.service;

import com.bountyquest.dto.analytics.*;
import com.bountyquest.dto.analytics.HabitAnalyticsResponse.HabitBreakdownItem;
import com.bountyquest.entity.*;
import com.bountyquest.enums.CheckinStatus;
import com.bountyquest.enums.TransactionType;
import com.bountyquest.exception.ResourceNotFoundException;
import com.bountyquest.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.WeekFields;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final UserRepository userRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final DailyActivityRepository dailyActivityRepository;
    private final HabitCheckinRepository habitCheckinRepository;
    private final XpTransactionRepository xpTransactionRepository;
    private final CycleTimeService cycleTimeService;
    private final StreakService streakService;

    @Transactional(readOnly = true)
    public ProductivityAnalyticsResponse getDailyAnalytics(
            Long userId, String range, LocalDate startDate, LocalDate endDate) {
        LocalDate[] window = resolveWindow(userId, range, startDate, endDate, 7);
        List<DailyActivity> rows = dailyActivityRepository
                .findByUserIdAndActivityDateBetweenOrderByActivityDateAsc(userId, window[0], window[1]);

        List<AnalyticsPoint> points = rows.stream()
                .map(r -> buildPoint(r.getActivityDate().toString(), List.of(r)))
                .toList();

        return buildProductivityResponse(window[0], window[1], rows, points);
    }

    @Transactional(readOnly = true)
    public ProductivityAnalyticsResponse getWeeklyAnalytics(
            Long userId, String range, LocalDate startDate, LocalDate endDate) {
        LocalDate[] window = resolveWindow(userId, range, startDate, endDate, 30);
        List<DailyActivity> rows = dailyActivityRepository
                .findByUserIdAndActivityDateBetweenOrderByActivityDateAsc(userId, window[0], window[1]);

        WeekFields wf = WeekFields.ISO;
        Map<String, List<DailyActivity>> byWeek = new LinkedHashMap<>();
        for (DailyActivity r : rows) {
            String key = r.getActivityDate().get(wf.weekBasedYear())
                    + "-W" + String.format("%02d", r.getActivityDate().get(wf.weekOfWeekBasedYear()));
            byWeek.computeIfAbsent(key, k -> new ArrayList<>()).add(r);
        }

        List<AnalyticsPoint> points = byWeek.entrySet().stream()
                .map(e -> buildPoint(e.getKey(), e.getValue()))
                .toList();

        return buildProductivityResponse(window[0], window[1], rows, points);
    }

    @Transactional(readOnly = true)
    public ProductivityAnalyticsResponse getMonthlyAnalytics(
            Long userId, String range, LocalDate startDate, LocalDate endDate) {
        LocalDate[] window = resolveWindow(userId, range, startDate, endDate, 180);
        List<DailyActivity> rows = dailyActivityRepository
                .findByUserIdAndActivityDateBetweenOrderByActivityDateAsc(userId, window[0], window[1]);

        Map<String, List<DailyActivity>> byMonth = new LinkedHashMap<>();
        for (DailyActivity r : rows) {
            String key = YearMonth.from(r.getActivityDate()).toString();
            byMonth.computeIfAbsent(key, k -> new ArrayList<>()).add(r);
        }

        List<AnalyticsPoint> points = byMonth.entrySet().stream()
                .map(e -> buildPoint(e.getKey(), e.getValue()))
                .toList();

        return buildProductivityResponse(window[0], window[1], rows, points);
    }

    @Transactional(readOnly = true)
    public HabitAnalyticsResponse getHabitAnalytics(
            Long userId, String range, LocalDate startDate, LocalDate endDate) {
        LocalDate[] window = resolveWindow(userId, range, startDate, endDate, 30);

        List<HabitCheckin> checkins = habitCheckinRepository.findByUserIdAndDateRange(userId, window[0], window[1]);
        Map<Long, int[]> streakMap = streakService.computeHabitAvoidanceStreaks(userId);

        int totalAvoided = 0;
        int totalPerformed = 0;

        Map<Long, String> habitNames = new LinkedHashMap<>();
        Map<Long, Integer> avoidedByTask = new HashMap<>();
        Map<Long, Integer> performedByTask = new HashMap<>();

        for (HabitCheckin hc : checkins) {
            Task task = hc.getOccurrence().getTask();
            habitNames.putIfAbsent(task.getId(), task.getTitle());
            if (hc.getCheckinStatus() == CheckinStatus.AVOIDED) {
                totalAvoided++;
                avoidedByTask.merge(task.getId(), 1, Integer::sum);
            } else if (hc.getCheckinStatus() == CheckinStatus.PERFORMED) {
                totalPerformed++;
                performedByTask.merge(task.getId(), 1, Integer::sum);
            }
        }

        String mostPerformedHabit = null;
        int mostPerformedCount = 0;
        String bestStreakHabit = null;
        int bestStreakDays = 0;

        List<HabitBreakdownItem> breakdown = new ArrayList<>();
        for (var entry : habitNames.entrySet()) {
            Long taskId = entry.getKey();
            String name = entry.getValue();
            int avoided = avoidedByTask.getOrDefault(taskId, 0);
            int performed = performedByTask.getOrDefault(taskId, 0);
            int[] streaks = streakMap.getOrDefault(taskId, new int[]{0, 0});

            if (performed > mostPerformedCount) {
                mostPerformedCount = performed;
                mostPerformedHabit = name;
            }
            if (streaks[1] > bestStreakDays) {
                bestStreakDays = streaks[1];
                bestStreakHabit = name;
            }

            int denom = avoided + performed;
            double rate = denom > 0 ? round2((avoided * 100.0) / denom) : 0.0;
            breakdown.add(new HabitBreakdownItem(taskId, name, avoided, performed, streaks[0], streaks[1], rate));
        }

        List<DailyActivity> rows = dailyActivityRepository
                .findByUserIdAndActivityDateBetweenOrderByActivityDateAsc(userId, window[0], window[1]);
        List<AnalyticsPoint> trend = rows.stream()
                .map(r -> buildPoint(r.getActivityDate().toString(), List.of(r)))
                .toList();

        int overallDenom = totalAvoided + totalPerformed;
        double overallRate = overallDenom > 0 ? round2((totalAvoided * 100.0) / overallDenom) : 0.0;

        return new HabitAnalyticsResponse(
                window[0],
                window[1],
                totalAvoided,
                totalPerformed,
                overallRate,
                mostPerformedHabit,
                mostPerformedCount,
                bestStreakHabit,
                bestStreakDays,
                breakdown,
                trend
        );
    }

    @Transactional(readOnly = true)
    public XpAnalyticsResponse getXpAnalytics(
            Long userId, String range, LocalDate startDate, LocalDate endDate) {
        LocalDate[] window = resolveWindow(userId, range, startDate, endDate, 30);

        Map<TransactionType, Long> byType = new EnumMap<>(TransactionType.class);
        for (Object[] row : xpTransactionRepository.sumXpByTypeInDateRange(userId, window[0], window[1])) {
            byType.put((TransactionType) row[0], ((Number) row[1]).longValue());
        }

        long posEarned = Math.max(0L, byType.getOrDefault(TransactionType.POSITIVE_QUEST_REWARD, 0L));
        long negAvoidEarned = Math.max(0L, byType.getOrDefault(TransactionType.NEGATIVE_QUEST_REWARD, 0L));
        long bonusEarned = Math.max(0L, byType.getOrDefault(TransactionType.ACHIEVEMENT_REWARD, 0L))
                + Math.max(0L, byType.getOrDefault(TransactionType.BONUS_REWARD, 0L));
        long posLost = Math.abs(Math.min(0L, byType.getOrDefault(TransactionType.POSITIVE_QUEST_PENALTY, 0L)));
        long negLost = Math.abs(Math.min(0L, byType.getOrDefault(TransactionType.NEGATIVE_QUEST_PENALTY, 0L)));

        long totalEarned = posEarned + negAvoidEarned + bonusEarned;
        long totalLost = posLost + negLost;

        List<DailyActivity> rows = dailyActivityRepository
                .findByUserIdAndActivityDateBetweenOrderByActivityDateAsc(userId, window[0], window[1]);
        List<AnalyticsPoint> series = rows.stream()
                .map(r -> buildPoint(r.getActivityDate().toString(), List.of(r)))
                .toList();

        return new XpAnalyticsResponse(
                window[0],
                window[1],
                totalEarned,
                totalLost,
                totalEarned - totalLost,
                posEarned,
                negAvoidEarned,
                bonusEarned,
                posLost,
                negLost,
                series
        );
    }

    private ProductivityAnalyticsResponse buildProductivityResponse(
            LocalDate start, LocalDate end, List<DailyActivity> rows, List<AnalyticsPoint> timeline) {
        int posTotal = rows.stream().mapToInt(DailyActivity::getPositiveTotal).sum();
        int posComp = rows.stream().mapToInt(DailyActivity::getPositiveCompleted).sum();
        int posMiss = rows.stream().mapToInt(DailyActivity::getPositiveMissed).sum();
        int negAvoid = rows.stream().mapToInt(DailyActivity::getNegativeAvoided).sum();
        int negPerf = rows.stream().mapToInt(DailyActivity::getNegativePerformed).sum();
        int xpEarned = rows.stream().mapToInt(DailyActivity::getXpEarned).sum();
        int xpLost = rows.stream().mapToInt(DailyActivity::getXpLost).sum();
        double rate = posTotal > 0 ? round2((posComp * 100.0) / posTotal) : 0.0;

        return new ProductivityAnalyticsResponse(
                start, end, rate, posComp, posMiss, negAvoid, negPerf, xpEarned, xpLost, xpEarned - xpLost, timeline
        );
    }

    private AnalyticsPoint buildPoint(String label, List<DailyActivity> bucket) {
        int posTotal = bucket.stream().mapToInt(DailyActivity::getPositiveTotal).sum();
        int posComp = bucket.stream().mapToInt(DailyActivity::getPositiveCompleted).sum();
        int posMiss = bucket.stream().mapToInt(DailyActivity::getPositiveMissed).sum();
        int negTotal = bucket.stream().mapToInt(DailyActivity::getNegativeTotal).sum();
        int negAvoid = bucket.stream().mapToInt(DailyActivity::getNegativeAvoided).sum();
        int negPerf = bucket.stream().mapToInt(DailyActivity::getNegativePerformed).sum();
        int xpEarned = bucket.stream().mapToInt(DailyActivity::getXpEarned).sum();
        int xpLost = bucket.stream().mapToInt(DailyActivity::getXpLost).sum();

        double compRate = posTotal > 0 ? round2((posComp * 100.0) / posTotal) : 0.0;
        double avoidRate = negTotal > 0 ? round2((negAvoid * 100.0) / negTotal) : 0.0;

        return new AnalyticsPoint(
                label, posTotal, posComp, posMiss, negTotal, negAvoid, negPerf,
                xpEarned, xpLost, xpEarned - xpLost, compRate, avoidRate
        );
    }

    private LocalDate[] resolveWindow(
            Long userId, String range, LocalDate startDate, LocalDate endDate, int defaultDays) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);

        LocalDate today = cycleTimeService.getCurrentCycleDate(
                cycleTimeService.resolveZone(user, settings),
                cycleTimeService.resolveResetTime(settings),
                Instant.now()
        );

        if (startDate != null && endDate != null) {
            return new LocalDate[]{startDate, endDate};
        }

        LocalDate resolvedEnd = endDate != null ? endDate : today;
        LocalDate resolvedStart = switch (range != null ? range.toLowerCase() : "") {
            case "7d" -> resolvedEnd.minusDays(6);
            case "30d" -> resolvedEnd.minusDays(29);
            case "3m" -> resolvedEnd.minusMonths(3);
            case "6m" -> resolvedEnd.minusMonths(6);
            default -> resolvedEnd.minusDays(defaultDays - 1L);
        };

        return new LocalDate[]{resolvedStart, resolvedEnd};
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}