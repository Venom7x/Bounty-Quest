package com.bountyquest.service;

import com.bountyquest.dto.player.DailyCalendarCell;
import com.bountyquest.dto.player.StreakSummaryResponse;
import com.bountyquest.entity.*;
import com.bountyquest.enums.CheckinStatus;
import com.bountyquest.exception.ResourceNotFoundException;
import com.bountyquest.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StreakService {

    private final PlayerProfileRepository playerProfileRepository;
    private final DailyActivityRepository dailyActivityRepository;
    private final HabitCheckinRepository habitCheckinRepository;
    private final UserRepository userRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final CycleTimeService cycleTimeService;

    public boolean evaluateSuccessfulDay(DailyActivity activity, UserSettings settings) {
        int totalTracked = activity.getPositiveTotal() + activity.getNegativeTotal();
        if (totalTracked == 0) {
            return false;
        }

        int goalPct = (settings != null && settings.getDailyGoal() != null) ? settings.getDailyGoal() : 70;
        boolean strictNegative = settings == null || Boolean.TRUE.equals(settings.getStrictNegativeStreak());

        boolean positivePassed = true;
        if (activity.getPositiveTotal() > 0) {
            double pct = (activity.getPositiveCompleted() * 100.0) / activity.getPositiveTotal();
            positivePassed = pct >= goalPct;
        }

        boolean negativePassed = !strictNegative || activity.getNegativePerformed() == 0;
        return positivePassed && negativePassed;
    }

    /**
     * Updates current_streak and longest_streak on player_profiles during 05:30 AM cycle settlement.
     */
    @Transactional
    public void updatePlayerStreakAfterCycle(PlayerProfile profile, boolean isSuccessfulDay) {
        if (isSuccessfulDay) {
            int nextStreak = profile.getCurrentStreak() + 1;
            profile.setCurrentStreak(nextStreak);
            if (nextStreak > profile.getLongestStreak()) {
                profile.setLongestStreak(nextStreak);
            }
        } else {
            profile.setCurrentStreak(0);
        }
        playerProfileRepository.save(profile);
    }

    /**
     * Computes consecutive AVOIDED day streaks per negative habit task ID.
     */
    @Transactional(readOnly = true)
    public Map<Long, int[]> computeHabitAvoidanceStreaks(Long userId) {
        List<HabitCheckin> allCheckins = habitCheckinRepository.findAllByUserIdOrderedByTaskAndDate(userId);
        Map<Long, List<HabitCheckin>> grouped = allCheckins.stream()
                .collect(Collectors.groupingBy(hc -> hc.getOccurrence().getTask().getId(), LinkedHashMap::new, Collectors.toList()));

        // Value array: [currentAvoidanceStreak, longestAvoidanceStreak]
        Map<Long, int[]> result = new LinkedHashMap<>();
        for (var entry : grouped.entrySet()) {
            int current = 0;
            int longest = 0;
            LocalDate prevDate = null;

            for (HabitCheckin hc : entry.getValue()) {
                LocalDate date = hc.getOccurrence().getScheduledDate();
                if (hc.getCheckinStatus() == CheckinStatus.AVOIDED) {
                    if (prevDate != null && prevDate.plusDays(1).equals(date)) {
                        current++;
                    } else {
                        current = 1;
                    }
                    longest = Math.max(longest, current);
                    prevDate = date;
                } else if (hc.getCheckinStatus() == CheckinStatus.PERFORMED) {
                    current = 0;
                    prevDate = null;
                }
                // EXCUSED or unresolved PENDING leaves streak unbroken but does not increment
            }
            result.put(entry.getKey(), new int[]{current, longest});
        }
        return result;
    }

    @Transactional(readOnly = true)
    public StreakSummaryResponse getStreakSummary(Long userId) {
        PlayerProfile profile = playerProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Player profile not found."));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);

        LocalDate today = cycleTimeService.getCurrentCycleDate(
                cycleTimeService.resolveZone(user, settings),
                cycleTimeService.resolveResetTime(settings),
                Instant.now()
        );

        List<DailyActivity> last30Days = dailyActivityRepository
                .findByUserIdAndActivityDateBetweenOrderByActivityDateAsc(userId, today.minusDays(29), today);
        List<DailyActivity> last7Days = dailyActivityRepository
                .findByUserIdAndActivityDateBetweenOrderByActivityDateAsc(userId, today.minusDays(6), today);

        int posTotal = last30Days.stream().mapToInt(DailyActivity::getPositiveTotal).sum();
        int posCompleted = last30Days.stream().mapToInt(DailyActivity::getPositiveCompleted).sum();
        int negTotal = last30Days.stream().mapToInt(DailyActivity::getNegativeTotal).sum();
        int negAvoided = last30Days.stream().mapToInt(DailyActivity::getNegativeAvoided).sum();

        long successfulInWeek = last7Days.stream().filter(d -> Boolean.TRUE.equals(d.getIsSuccessfulDay())).count();

        double posRate = posTotal > 0 ? round2((posCompleted * 100.0) / posTotal) : 0.0;
        double negRate = negTotal > 0 ? round2((negAvoided * 100.0) / negTotal) : 0.0;
        double weeklyScore = round2((successfulInWeek * 100.0) / 7.0);

        List<DailyCalendarCell> calendar = last30Days.stream().map(this::toCalendarCell).toList();

        return new StreakSummaryResponse(
                profile.getCurrentStreak(),
                profile.getLongestStreak(),
                posRate,
                negRate,
                weeklyScore,
                calendar
        );
    }

    public DailyCalendarCell toCalendarCell(DailyActivity a) {
        return new DailyCalendarCell(
                a.getActivityDate(),
                a.getPositiveTotal(),
                a.getPositiveCompleted(),
                a.getPositiveMissed(),
                a.getNegativeTotal(),
                a.getNegativeAvoided(),
                a.getNegativePerformed(),
                a.getXpEarned(),
                a.getXpLost(),
                a.getNetXp(),
                Boolean.TRUE.equals(a.getIsSuccessfulDay())
        );
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}