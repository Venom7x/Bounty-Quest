package com.bountyquest.scheduler;

import com.bountyquest.dto.xp.XpMutationResult;
import com.bountyquest.entity.*;
import com.bountyquest.enums.*;
import com.bountyquest.repository.*;
import com.bountyquest.service.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class DailyCycleProcessorService {

    private final UserRepository userRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final PlayerProfileRepository playerProfileRepository;
    private final QuestOccurrenceRepository occurrenceRepository;
    private final HabitCheckinRepository habitCheckinRepository;
    private final XpTransactionRepository xpTransactionRepository;
    private final DailyActivityRepository dailyActivityRepository;
    private final DailyProcessingLogRepository processingLogRepository;
    private final CycleTimeService cycleTimeService;
    private final XpLedgerService xpLedgerService;
    private final StreakService streakService;
    private final AchievementService achievementService;
    private final QuestOccurrenceService occurrenceService;

    /**
     * Settles one user's daily cycle atomically and idempotently.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void processUserCycle(Long userId, LocalDate cycleDate) {
        // 0. Guard against duplicate execution
        if (processingLogRepository.existsByUserIdAndCycleDateAndProcessingStatus(
                userId, cycleDate, ProcessingStatus.COMPLETED)) {
            return;
        }

        User user = userRepository.findById(userId).orElse(null);
        if (user == null || !Boolean.TRUE.equals(user.getIsActive())) {
            return;
        }

        DailyProcessingLog logEntry = processingLogRepository.findByUserIdAndCycleDate(userId, cycleDate)
                .orElseGet(() -> DailyProcessingLog.builder()
                        .user(user)
                        .cycleDate(cycleDate)
                        .build());

        logEntry.setProcessingStatus(ProcessingStatus.IN_PROGRESS);
        logEntry.setErrorMessage(null);
        logEntry = processingLogRepository.saveAndFlush(logEntry);

        // Lock player_profiles early to serialize with any concurrent user requests
        PlayerProfile profile = playerProfileRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new IllegalStateException("Missing player_profile for user " + userId));

        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);
        ZoneId zone = cycleTimeService.resolveZone(user, settings);
        LocalTime resetTime = cycleTimeService.resolveResetTime(settings);
        MissingCheckinPolicy missingPolicy = settings != null
                ? settings.getMissingCheckinPolicy()
                : MissingCheckinPolicy.NO_ACTION;

        Instant now = Instant.now();

        // Ensure recurring occurrences for this cycle existed (important during multi-day downtime catch-up)
        occurrenceService.spawnActiveRecurringTasksForDate(userId, cycleDate, zone, resetTime);

        List<QuestOccurrence> occurrences = occurrenceRepository.findByUserIdAndDateWithTask(userId, cycleDate);
        Map<Long, HabitCheckin> checkinsByOcc = habitCheckinRepository.findByUserIdAndDate(userId, cycleDate)
                .stream()
                .collect(Collectors.toMap(hc -> hc.getOccurrence().getId(), Function.identity(), (a, b) -> a));

        int posProcessed = 0;
        int negProcessed = 0;

        int posTotal = 0;
        int posCompleted = 0;
        int posMissed = 0;

        int negTotal = 0;
        int negAvoided = 0;
        int negPerformed = 0;

        // STEP 1 & STEP 2: Process Positive Quests and Negative Habits
        for (QuestOccurrence occ : occurrences) {
            Task task = occ.getTask();

            if (task.getTaskType() == TaskType.POSITIVE) {
                posProcessed++;

                if (occ.getStatus() == OccurrenceStatus.CANCELLED) {
                    if (occ.getProcessedAt() == null) {
                        occ.setProcessedAt(now);
                        occurrenceRepository.save(occ);
                    }
                    continue;
                }

                posTotal++;

                if (occ.getStatus() == OccurrenceStatus.COMPLETED) {
                    // Safety net: award XP only if not already settled at completion time
                    if (occ.getProcessedAt() == null) {
                        XpMutationResult res = xpLedgerService.applyXpChange(
                                userId, task, occ,
                                TransactionType.POSITIVE_QUEST_REWARD,
                                task.getXpReward(),
                                "Completed: " + task.getTitle(),
                                "POS_REWARD:OCC_" + occ.getId(),
                                cycleDate
                        );
                        occ.setXpAwarded(Math.max(0, res.actualXpDelta()));
                        occ.setProcessedAt(now);
                        occurrenceRepository.save(occ);
                    }
                    posCompleted++;
                } else {
                    // PENDING, IN_PROGRESS, or already MISSED
                    if (occ.getStatus() != OccurrenceStatus.MISSED || occ.getProcessedAt() == null) {
                        XpMutationResult res = xpLedgerService.applyXpChange(
                                userId, task, occ,
                                TransactionType.POSITIVE_QUEST_PENALTY,
                                -task.getXpPenalty(),
                                "Missed Positive Quest: " + task.getTitle(),
                                "POS_PENALTY:OCC_" + occ.getId(),
                                cycleDate
                        );
                        occ.setStatus(OccurrenceStatus.MISSED);
                        occ.setXpDeducted(Math.abs(Math.min(0, res.actualXpDelta())));
                        occ.setProcessedAt(now);
                        occurrenceRepository.save(occ);
                    }
                    posMissed++;
                }
            } else {
                // NEGATIVE HABIT
                negProcessed++;
                if (occ.getStatus() == OccurrenceStatus.CANCELLED) {
                    continue;
                }

                HabitCheckin checkin = checkinsByOcc.get(occ.getId());
                if (checkin == null) {
                    checkin = habitCheckinRepository.save(HabitCheckin.builder()
                            .occurrence(occ)
                            .user(user)
                            .checkinStatus(CheckinStatus.PENDING)
                            .revisionCount(0)
                            .build());
                }

                CheckinStatus status = checkin.getCheckinStatus();

                // Apply configurable missing-check-in policy if still PENDING at 05:30 AM
                if (status == CheckinStatus.PENDING) {
                    switch (missingPolicy) {
                        case NO_ACTION -> {
                            // Default: never assume performed; leave PENDING with 0 XP until user resolves
                        }
                        case AUTO_AVOIDED -> {
                            status = CheckinStatus.AVOIDED;
                            checkin.setCheckinStatus(status);
                            checkin.setRevisionCount(checkin.getRevisionCount() + 1);
                            checkin.setCheckedAt(now);
                            checkin.setNotes("Auto-resolved as AVOIDED by missing-checkin policy.");
                            habitCheckinRepository.save(checkin);
                        }
                        case AUTO_PERFORMED -> {
                            status = CheckinStatus.PERFORMED;
                            checkin.setCheckinStatus(status);
                            checkin.setRevisionCount(checkin.getRevisionCount() + 1);
                            checkin.setCheckedAt(now);
                            checkin.setNotes("Auto-resolved as PERFORMED by missing-checkin policy.");
                            habitCheckinRepository.save(checkin);
                        }
                        case EXCUSED -> {
                            status = CheckinStatus.EXCUSED;
                            checkin.setCheckinStatus(status);
                            checkin.setCheckedAt(now);
                            habitCheckinRepository.save(checkin);
                        }
                    }
                }

                if (status == CheckinStatus.EXCUSED) {
                    occ.setStatus(OccurrenceStatus.RESOLVED);
                    occ.setProcessedAt(now);
                    occurrenceRepository.save(occ);
                    continue;
                }

                negTotal++;

                if (status == CheckinStatus.AVOIDED) {
                    if (occ.getProcessedAt() == null) {
                        int ver = Math.max(1, checkin.getRevisionCount());
                        XpMutationResult res = xpLedgerService.applyXpChange(
                                userId, task, occ,
                                TransactionType.NEGATIVE_QUEST_REWARD,
                                task.getXpReward(),
                                "Avoided Negative Habit: " + task.getTitle(),
                                "NEG_CHECKIN:OCC_" + occ.getId() + ":V" + ver,
                                cycleDate
                        );
                        occ.setStatus(OccurrenceStatus.RESOLVED);
                        occ.setXpAwarded(Math.max(0, res.actualXpDelta()));
                        occ.setProcessedAt(now);
                        occurrenceRepository.save(occ);
                    }
                    negAvoided++;
                } else if (status == CheckinStatus.PERFORMED) {
                    if (occ.getProcessedAt() == null) {
                        int ver = Math.max(1, checkin.getRevisionCount());
                        XpMutationResult res = xpLedgerService.applyXpChange(
                                userId, task, occ,
                                TransactionType.NEGATIVE_QUEST_PENALTY,
                                -task.getXpPenalty(),
                                "Performed Negative Habit: " + task.getTitle(),
                                "NEG_CHECKIN:OCC_" + occ.getId() + ":V" + ver,
                                cycleDate
                        );
                        occ.setStatus(OccurrenceStatus.RESOLVED);
                        occ.setXpDeducted(Math.abs(Math.min(0, res.actualXpDelta())));
                        occ.setProcessedAt(now);
                        occurrenceRepository.save(occ);
                    }
                    negPerformed++;
                }
            }
        }

        // STEP 3 & STEP 4: Aggregate Daily XP from authoritative ledger & persist daily_activity
        List<XpTransaction> cycleTxs = xpTransactionRepository.findByUserIdAndCycleDate(userId, cycleDate);
        int totalXpEarned = cycleTxs.stream().filter(t -> t.getXpAmount() > 0).mapToInt(XpTransaction::getXpAmount).sum();
        int totalXpLost = cycleTxs.stream().filter(t -> t.getXpAmount() < 0).mapToInt(t -> Math.abs(t.getXpAmount())).sum();
        int netXp = totalXpEarned - totalXpLost;

        DailyActivity activity = dailyActivityRepository.findByUserIdAndActivityDate(userId, cycleDate)
                .orElseGet(() -> DailyActivity.builder()
                        .user(user)
                        .activityDate(cycleDate)
                        .build());

        activity.setPositiveTotal(posTotal);
        activity.setPositiveCompleted(posCompleted);
        activity.setPositiveMissed(posMissed);
        activity.setNegativeTotal(negTotal);
        activity.setNegativeAvoided(negAvoided);
        activity.setNegativePerformed(negPerformed);
        activity.setXpEarned(totalXpEarned);
        activity.setXpLost(totalXpLost);
        activity.setNetXp(netXp);

        boolean successfulDay = streakService.evaluateSuccessfulDay(activity, settings);
        activity.setIsSuccessfulDay(successfulDay);
        dailyActivityRepository.save(activity);

        // Update streaks and evaluate milestone/streak/comeback achievements
        streakService.updatePlayerStreakAfterCycle(profile, successfulDay);
        achievementService.evaluateAllForUser(userId, cycleDate);

        // STEP 5: Spawn recurring quests and negative habits for the next daily cycle
        LocalDate nextCycleDate = cycleDate.plusDays(1);
        occurrenceService.spawnActiveRecurringTasksForDate(userId, nextCycleDate, zone, resetTime);

        // STEP 6: Finalize daily processing log
        logEntry.setProcessingStatus(ProcessingStatus.COMPLETED);
        logEntry.setPositiveQuestsProcessed(posProcessed);
        logEntry.setNegativeQuestsProcessed(negProcessed);
        logEntry.setTotalXpEarned(totalXpEarned);
        logEntry.setTotalXpLost(totalXpLost);
        logEntry.setCompletedAt(Instant.now());
        processingLogRepository.save(logEntry);

        log.info("Settled daily cycle {} for user {} (pos={}, neg={}, +{} XP / -{} XP)",
                cycleDate, userId, posProcessed, negProcessed, totalXpEarned, totalXpLost);
    }
}