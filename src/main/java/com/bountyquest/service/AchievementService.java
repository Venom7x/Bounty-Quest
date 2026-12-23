package com.bountyquest.service;

import com.bountyquest.dto.achievement.AchievementResponse;
import com.bountyquest.entity.*;
import com.bountyquest.enums.CheckinStatus;
import com.bountyquest.enums.Difficulty;
import com.bountyquest.enums.TransactionType;
import com.bountyquest.event.GameplayEvents.*;
import com.bountyquest.repository.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AchievementService {

    private final AchievementRepository achievementRepository;
    private final UserAchievementRepository userAchievementRepository;
    private final PlayerProfileRepository playerProfileRepository;
    private final QuestOccurrenceRepository occurrenceRepository;
    private final HabitCheckinRepository habitCheckinRepository;
    private final DailyActivityRepository dailyActivityRepository;
    private final StreakService streakService;
    private final XpLedgerService xpLedgerService;
    private final ObjectMapper objectMapper;

    @EventListener
    public void onQuestCompleted(QuestCompletedEvent event) {
        evaluateAllForUser(event.userId(), event.cycleDate());
    }

    @EventListener
    public void onHabitCheckedIn(HabitCheckedInEvent event) {
        if (event.status() == CheckinStatus.AVOIDED) {
            evaluateAllForUser(event.userId(), event.cycleDate());
        }
    }

    @EventListener
    public void onXpChanged(XpChangedEvent event) {
        evaluateAllForUser(event.userId(), event.cycleDate());
    }

    @Transactional
    public List<AchievementResponse> evaluateAllForUser(Long userId, LocalDate cycleDate) {
        Set<Long> unlockedIds = userAchievementRepository.findUnlockedAchievementIdsByUserId(userId);
        List<Achievement> lockedAchievements = achievementRepository.findAll().stream()
                .filter(a -> !unlockedIds.contains(a.getId()))
                .toList();

        if (lockedAchievements.isEmpty()) {
            return List.of();
        }

        PlayerProfile profile = playerProfileRepository.findByUserId(userId).orElse(null);
        if (profile == null) {
            return List.of();
        }

        // Lazy-cached metrics so DB queries run at most once per evaluation pass
        Long positiveCompleted = null;
        Long positiveHardCompleted = null;
        Long negativeAvoidedTotal = null;
        Map<Long, int[]> habitStreaks = null;
        List<DailyActivity> recent14Days = null;

        List<AchievementResponse> newlyUnlocked = new ArrayList<>();

        for (Achievement achievement : lockedAchievements) {
            JsonNode cond = parseCondition(achievement.getUnlockCondition());
            if (cond == null || !cond.has("metric")) {
                continue;
            }

            String metric = cond.get("metric").asText();
            boolean qualified = false;

            switch (metric) {
                case "POSITIVE_COMPLETED_TOTAL" -> {
                    if (positiveCompleted == null) {
                        positiveCompleted = occurrenceRepository.countCompletedPositiveByUser(userId);
                    }
                    qualified = positiveCompleted >= cond.path("target").asInt(Integer.MAX_VALUE);
                }
                case "POSITIVE_HARD_COMPLETED_TOTAL" -> {
                    if (positiveHardCompleted == null) {
                        positiveHardCompleted = occurrenceRepository.countCompletedPositiveByDifficulty(
                                userId, List.of(Difficulty.HARD, Difficulty.EPIC));
                    }
                    qualified = positiveHardCompleted >= cond.path("target").asInt(Integer.MAX_VALUE);
                }
                case "CURRENT_STREAK_DAYS" -> {
                    int target = cond.path("target").asInt(Integer.MAX_VALUE);
                    qualified = Math.max(profile.getCurrentStreak(), profile.getLongestStreak()) >= target;
                }
                case "NEGATIVE_AVOIDED_TOTAL" -> {
                    if (negativeAvoidedTotal == null) {
                        negativeAvoidedTotal = habitCheckinRepository.countByUserIdAndCheckinStatus(
                                userId, CheckinStatus.AVOIDED);
                    }
                    qualified = negativeAvoidedTotal >= cond.path("target").asInt(Integer.MAX_VALUE);
                }
                case "SINGLE_HABIT_AVOID_STREAK" -> {
                    if (habitStreaks == null) {
                        habitStreaks = streakService.computeHabitAvoidanceStreaks(userId);
                    }
                    int target = cond.path("target").asInt(Integer.MAX_VALUE);
                    qualified = habitStreaks.values().stream().anyMatch(pair -> pair[1] >= target);
                }
                case "MULTI_HABIT_AVOID_STREAK" -> {
                    if (habitStreaks == null) {
                        habitStreaks = streakService.computeHabitAvoidanceStreaks(userId);
                    }
                    int habitsReq = cond.path("habitsRequired").asInt(3);
                    int daysReq = cond.path("daysRequired").asInt(7);
                    long matchingHabits = habitStreaks.values().stream()
                            .filter(pair -> pair[1] >= daysReq)
                            .count();
                    qualified = matchingHabits >= habitsReq;
                }
                case "LEVEL_REACHED" -> {
                    qualified = profile.getCurrentLevel() >= cond.path("target").asInt(Integer.MAX_VALUE);
                }
                case "COMEBACK_WEEK" -> {
                    if (recent14Days == null) {
                        recent14Days = dailyActivityRepository.findTop14ByUserIdOrderByActivityDateDesc(userId);
                    }
                    if (recent14Days.size() >= 14) {
                        int minSuccessDays = cond.path("minSuccessfulDays").asInt(5);
                        List<DailyActivity> thisWeek = recent14Days.subList(0, 7);
                        List<DailyActivity> prevWeek = recent14Days.subList(7, 14);
                        int prevWeekNetXp = prevWeek.stream().mapToInt(DailyActivity::getNetXp).sum();
                        long thisWeekSuccessDays = thisWeek.stream()
                                .filter(d -> Boolean.TRUE.equals(d.getIsSuccessfulDay()))
                                .count();
                        int thisWeekNetXp = thisWeek.stream().mapToInt(DailyActivity::getNetXp).sum();
                        qualified = prevWeekNetXp < 0 && thisWeekNetXp > 0 && thisWeekSuccessDays >= minSuccessDays;
                    }
                }
                default -> log.warn("Unsupported achievement metric: {}", metric);
            }

            if (qualified && !userAchievementRepository.existsByUserIdAndAchievementId(userId, achievement.getId())) {
                UserAchievement saved = userAchievementRepository.save(UserAchievement.builder()
                        .user(profile.getUser())
                        .achievement(achievement)
                        .build());

                if (achievement.getXpBonus() != null && achievement.getXpBonus() > 0) {
                    xpLedgerService.applyXpChange(
                            userId,
                            null,
                            null,
                            TransactionType.ACHIEVEMENT_REWARD,
                            achievement.getXpBonus(),
                            "Unlocked Achievement: " + achievement.getName(),
                            "ACH:U_" + userId + ":A_" + achievement.getId(),
                            cycleDate
                    );
                }

                newlyUnlocked.add(toResponse(achievement, true, saved.getUnlockedAt()));
            }
        }

        return newlyUnlocked;
    }

    @Transactional(readOnly = true)
    public List<AchievementResponse> getAllAchievementsForUser(Long userId) {
        Map<Long, Instant> unlockedMap = userAchievementRepository.findAllUnlockedWithDetails(userId)
                .stream()
                .collect(Collectors.toMap(ua -> ua.getAchievement().getId(), UserAchievement::getUnlockedAt));

        return achievementRepository.findAll().stream()
                .map(a -> toResponse(a, unlockedMap.containsKey(a.getId()), unlockedMap.get(a.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AchievementResponse> getUnlockedAchievements(Long userId) {
        return userAchievementRepository.findAllUnlockedWithDetails(userId).stream()
                .map(ua -> toResponse(ua.getAchievement(), true, ua.getUnlockedAt()))
                .toList();
    }

    private AchievementResponse toResponse(Achievement a, boolean unlocked, Instant unlockedAt) {
        return new AchievementResponse(
                a.getId(),
                a.getCode(),
                a.getName(),
                a.getDescription(),
                a.getIcon(),
                a.getAchievementType(),
                a.getXpBonus(),
                unlocked,
                unlockedAt
        );
    }

    private JsonNode parseCondition(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception ex) {
            log.error("Failed to parse achievement unlock_condition JSON: {}", json, ex);
            return null;
        }
    }
}