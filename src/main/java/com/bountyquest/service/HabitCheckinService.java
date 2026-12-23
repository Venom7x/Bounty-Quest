package com.bountyquest.service;

import com.bountyquest.dto.habit.*;
import com.bountyquest.dto.xp.XpMutationResult;
import com.bountyquest.entity.*;
import com.bountyquest.enums.*;
import com.bountyquest.event.GameplayEvents.HabitCheckedInEvent;
import com.bountyquest.exception.BusinessRuleException;
import com.bountyquest.exception.ResourceNotFoundException;
import com.bountyquest.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class HabitCheckinService {

    private static final List<TransactionType> HABIT_TX_TYPES = List.of(
            TransactionType.NEGATIVE_QUEST_REWARD,
            TransactionType.NEGATIVE_QUEST_PENALTY
    );

    private final UserRepository userRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final TaskRepository taskRepository;
    private final QuestOccurrenceRepository occurrenceRepository;
    private final HabitCheckinRepository habitCheckinRepository;
    private final XpTransactionRepository xpTransactionRepository;
    private final DailyActivityRepository dailyActivityRepository;
    private final CycleTimeService cycleTimeService;
    private final QuestOccurrenceService occurrenceService;
    private final XpLedgerService xpLedgerService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public HabitActionResponse submitCheckin(Long userId, Long taskId, HabitCheckinRequest req) {
        if (req.status() == CheckinStatus.PENDING) {
            throw new BusinessRuleException("Check-in status must be AVOIDED, PERFORMED, or EXCUSED.");
        }

        Task task = taskRepository.findByIdAndUserIdAndDeletedAtIsNull(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Negative habit not found."));
        if (task.getTaskType() != TaskType.NEGATIVE) {
            throw new BusinessRuleException("This endpoint only applies to NEGATIVE habits.");
        }

        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);
        ZoneId zone = cycleTimeService.resolveZone(task.getUser(), settings);
        LocalTime resetTime = cycleTimeService.resolveResetTime(settings);
        LocalDate targetDate = req.date() != null
                ? req.date()
                : cycleTimeService.getCurrentCycleDate(zone, resetTime, Instant.now());

        QuestOccurrence occ = occurrenceService.spawnOccurrenceIfAbsent(task, targetDate, zone, resetTime);
        HabitCheckin checkin = habitCheckinRepository.findByOccurrenceIdAndUserId(occ.getId(), userId)
                .orElseGet(() -> habitCheckinRepository.save(HabitCheckin.builder()
                        .occurrence(occ)
                        .user(task.getUser())
                        .checkinStatus(CheckinStatus.PENDING)
                        .revisionCount(0)
                        .build()));

        if (checkin.getCheckinStatus() != CheckinStatus.PENDING) {
            throw new BusinessRuleException("Habit already checked in for " + targetDate
                    + ". Use PUT /api/habits/checkins/" + checkin.getId() + " to correct it.");
        }

        int nextVersion = checkin.getRevisionCount() + 1;
        Instant now = Instant.now();

        XpMutationResult xpResult = applyHabitXp(userId, task, occ, req.status(), nextVersion);

        checkin.setCheckinStatus(req.status());
        checkin.setNotes(req.notes());
        checkin.setRevisionCount(nextVersion);
        checkin.setCheckedAt(now);
        habitCheckinRepository.save(checkin);

        occ.setStatus(OccurrenceStatus.RESOLVED);
        occ.setCompletedAt(now);
        occ.setProcessedAt(now);
        occ.setXpAwarded(xpResult.actualXpDelta() > 0 ? xpResult.actualXpDelta() : 0);
        occ.setXpDeducted(xpResult.actualXpDelta() < 0 ? Math.abs(xpResult.actualXpDelta()) : 0);
        occurrenceRepository.save(occ);

        // If user resolved a previously unresolved cycle retroactively, sync daily_activity
        syncDailyActivityIfExists(userId, occ.getScheduledDate(), CheckinStatus.PENDING, req.status(), xpResult.actualXpDelta());

        eventPublisher.publishEvent(new HabitCheckedInEvent(userId, task.getId(), req.status(), occ.getScheduledDate()));
        return new HabitActionResponse(toResponse(checkin), xpResult);
    }

    /**
     * Controlled correction for accidental negative habit check-ins:
     * 1. Posts an offsetting REVERSAL transaction for the previous active XP entry.
     * 2. Posts a new versioned XP transaction for the corrected status.
     * 3. Synchronizes daily_activity if that cycle date was already settled.
     */
    @Transactional
    public HabitActionResponse correctCheckin(Long userId, Long checkinId, HabitCorrectionRequest req) {
        if (req.newStatus() == CheckinStatus.PENDING) {
            throw new BusinessRuleException("Corrected status must be AVOIDED, PERFORMED, or EXCUSED.");
        }

        HabitCheckin checkin = habitCheckinRepository.findByIdAndUserId(checkinId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Habit check-in not found."));

        CheckinStatus oldStatus = checkin.getCheckinStatus();
        if (oldStatus == req.newStatus()) {
            throw new BusinessRuleException("Habit check-in is already marked as " + oldStatus + ".");
        }

        QuestOccurrence occ = checkin.getOccurrence();
        Task task = occ.getTask();
        int netDeltaForDay = 0;

        // Step 1: Reverse prior active transaction for this occurrence (if any)
        var priorTxOpt = xpTransactionRepository
                .findTopByOccurrenceIdAndTransactionTypeInOrderByCreatedAtDesc(occ.getId(), HABIT_TX_TYPES);

        if (priorTxOpt.isPresent()) {
            XpTransaction priorTx = priorTxOpt.get();
            XpMutationResult revResult = xpLedgerService.applyXpChange(
                    userId,
                    task,
                    occ,
                    TransactionType.REVERSAL,
                    -priorTx.getXpAmount(),
                    "Reversal of accidental check-in (" + oldStatus + "): " + task.getTitle(),
                    "REV:TX_" + priorTx.getId(),
                    occ.getScheduledDate()
            );
            netDeltaForDay += revResult.actualXpDelta();
        }

        // Step 2: Apply new versioned transaction
        int newVersion = checkin.getRevisionCount() + 1;
        XpMutationResult newResult = applyHabitXp(userId, task, occ, req.newStatus(), newVersion);
        netDeltaForDay += newResult.actualXpDelta();

        Instant now = Instant.now();
        checkin.setCheckinStatus(req.newStatus());
        if (req.notes() != null) {
            checkin.setNotes(req.notes());
        }
        checkin.setRevisionCount(newVersion);
        checkin.setCheckedAt(now);
        habitCheckinRepository.save(checkin);

        occ.setStatus(OccurrenceStatus.RESOLVED);
        occ.setProcessedAt(now);
        occ.setXpAwarded(newResult.actualXpDelta() > 0 ? newResult.actualXpDelta() : 0);
        occ.setXpDeducted(newResult.actualXpDelta() < 0 ? Math.abs(newResult.actualXpDelta()) : 0);
        occurrenceRepository.save(occ);

        // Step 3: Keep historical daily_activity accurate if already finalized
        syncDailyActivityIfExists(userId, occ.getScheduledDate(), oldStatus, req.newStatus(), netDeltaForDay);

        eventPublisher.publishEvent(new HabitCheckedInEvent(userId, task.getId(), req.newStatus(), occ.getScheduledDate()));
        return new HabitActionResponse(toResponse(checkin), newResult);
    }

    @Transactional(readOnly = true)
    public List<HabitCheckinResponse> getCheckinsForDate(Long userId, LocalDate requestedDate) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);
        LocalDate targetDate = requestedDate != null
                ? requestedDate
                : cycleTimeService.getCurrentCycleDate(
                cycleTimeService.resolveZone(user, settings),
                cycleTimeService.resolveResetTime(settings),
                Instant.now()
        );

        return habitCheckinRepository.findByUserIdAndDate(userId, targetDate)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<HabitCheckinResponse> getHabitHistory(Long userId, Long taskId) {
        taskRepository.findByIdAndUserIdAndDeletedAtIsNull(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Negative habit not found."));
        return habitCheckinRepository.findHistoryByUserIdAndTaskId(userId, taskId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private XpMutationResult applyHabitXp(
            Long userId, Task task, QuestOccurrence occ, CheckinStatus status, int version) {
        String key = "NEG_CHECKIN:OCC_" + occ.getId() + ":V" + version;
        return switch (status) {
            case AVOIDED -> xpLedgerService.applyXpChange(
                    userId, task, occ,
                    TransactionType.NEGATIVE_QUEST_REWARD,
                    task.getXpReward(),
                    "Avoided Negative Habit: " + task.getTitle(),
                    key,
                    occ.getScheduledDate()
            );
            case PERFORMED -> xpLedgerService.applyXpChange(
                    userId, task, occ,
                    TransactionType.NEGATIVE_QUEST_PENALTY,
                    -task.getXpPenalty(),
                    "Performed Negative Habit: " + task.getTitle(),
                    key,
                    occ.getScheduledDate()
            );
            case EXCUSED, PENDING -> xpLedgerService.applyXpChange(
                    userId, task, occ,
                    TransactionType.MANUAL_ADJUSTMENT,
                    0,
                    "Excused Negative Habit: " + task.getTitle(),
                    key,
                    occ.getScheduledDate()
            );
        };
    }

    private void syncDailyActivityIfExists(
            Long userId, LocalDate date, CheckinStatus oldStatus, CheckinStatus newStatus, int netXpDelta) {
        dailyActivityRepository.findByUserIdAndActivityDate(userId, date).ifPresent(activity -> {
            if (oldStatus == CheckinStatus.AVOIDED) {
                activity.setNegativeAvoided(Math.max(0, activity.getNegativeAvoided() - 1));
            } else if (oldStatus == CheckinStatus.PERFORMED) {
                activity.setNegativePerformed(Math.max(0, activity.getNegativePerformed() - 1));
            }

            if (newStatus == CheckinStatus.AVOIDED) {
                activity.setNegativeAvoided(activity.getNegativeAvoided() + 1);
            } else if (newStatus == CheckinStatus.PERFORMED) {
                activity.setNegativePerformed(activity.getNegativePerformed() + 1);
            }

            if (netXpDelta > 0) {
                activity.setXpEarned(activity.getXpEarned() + netXpDelta);
            } else if (netXpDelta < 0) {
                activity.setXpLost(activity.getXpLost() + Math.abs(netXpDelta));
            }
            activity.setNetXp(activity.getXpEarned() - activity.getXpLost());
            dailyActivityRepository.save(activity);
        });
    }

    private HabitCheckinResponse toResponse(HabitCheckin hc) {
        QuestOccurrence occ = hc.getOccurrence();
        Task task = occ.getTask();
        return new HabitCheckinResponse(
                hc.getId(),
                occ.getId(),
                task.getId(),
                task.getTitle(),
                task.getDifficulty(),
                task.getXpReward(),
                task.getXpPenalty(),
                occ.getScheduledDate(),
                hc.getCheckinStatus(),
                hc.getNotes(),
                hc.getRevisionCount(),
                hc.getCheckedAt(),
                occ.getXpAwarded(),
                occ.getXpDeducted()
        );
    }
}