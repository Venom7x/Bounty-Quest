package com.bountyquest.service;

import com.bountyquest.dto.quest.CreateDailyQuestRequest;
import com.bountyquest.dto.quest.QuestActionResponse;
import com.bountyquest.dto.quest.QuestOccurrenceResponse;
import com.bountyquest.dto.xp.XpMutationResult;
import com.bountyquest.entity.*;
import com.bountyquest.enums.*;
import com.bountyquest.event.GameplayEvents.QuestCompletedEvent;
import com.bountyquest.exception.BusinessRuleException;
import com.bountyquest.exception.ResourceNotFoundException;
import com.bountyquest.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class QuestOccurrenceService {

    private final UserRepository userRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final TaskCategoryRepository taskCategoryRepository;
    private final TaskRepository taskRepository;
    private final QuestOccurrenceRepository occurrenceRepository;
    private final HabitCheckinRepository habitCheckinRepository;
    private final CycleTimeService cycleTimeService;
    private final XpLedgerService xpLedgerService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public QuestOccurrence spawnOccurrenceIfAbsent(Task task, LocalDate cycleDate, ZoneId zone, LocalTime resetTime) {
        return occurrenceRepository.findByTaskIdAndScheduledDate(task.getId(), cycleDate)
                .orElseGet(() -> {
                    QuestOccurrence created = occurrenceRepository.save(QuestOccurrence.builder()
                            .task(task)
                            .user(task.getUser())
                            .scheduledDate(cycleDate)
                            .cycleStartAt(cycleTimeService.getCycleStartInstant(cycleDate, zone, resetTime))
                            .cycleEndAt(cycleTimeService.getCycleEndInstant(cycleDate, zone, resetTime))
                            .status(OccurrenceStatus.PENDING)
                            .xpAwarded(0)
                            .xpDeducted(0)
                            .build());

                    if (task.getTaskType() == TaskType.NEGATIVE) {
                        habitCheckinRepository.save(HabitCheckin.builder()
                                .occurrence(created)
                                .user(task.getUser())
                                .checkinStatus(CheckinStatus.PENDING)
                                .revisionCount(0)
                                .build());
                    }
                    return created;
                });
    }

    @Transactional
    public List<QuestOccurrenceResponse> getDailyQuests(Long userId, LocalDate requestedDate) {
        User user = getUser(userId);
        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);
        ZoneId zone = cycleTimeService.resolveZone(user, settings);
        LocalTime resetTime = cycleTimeService.resolveResetTime(settings);
        LocalDate currentCycleDate = cycleTimeService.getCurrentCycleDate(zone, resetTime, Instant.now());
        LocalDate targetDate = requestedDate != null ? requestedDate : currentCycleDate;

        // Ensure today's active recurring tasks are materialized before querying
        if (targetDate.equals(currentCycleDate)) {
            spawnActiveRecurringTasksForDate(userId, targetDate, zone, resetTime);
        }

        List<QuestOccurrence> occurrences = occurrenceRepository.findByUserIdAndDateWithTask(userId, targetDate);
        Map<Long, HabitCheckin> checkinsByOccId = habitCheckinRepository.findByUserIdAndDate(userId, targetDate)
                .stream()
                .collect(Collectors.toMap(hc -> hc.getOccurrence().getId(), Function.identity(), (a, b) -> a));

        return occurrences.stream()
                .map(occ -> toResponse(occ, checkinsByOccId.get(occ.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<QuestOccurrenceResponse> getWeeklyQuests(Long userId, LocalDate referenceDate) {
        User user = getUser(userId);
        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);
        ZoneId zone = cycleTimeService.resolveZone(user, settings);
        LocalTime resetTime = cycleTimeService.resolveResetTime(settings);
        LocalDate anchor = referenceDate != null
                ? referenceDate
                : cycleTimeService.getCurrentCycleDate(zone, resetTime, Instant.now());

        LocalDate weekStart = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6);

        return occurrenceRepository.findByUserIdAndDateRangeWithTask(userId, weekStart, weekEnd)
                .stream()
                .map(occ -> toResponse(occ, null))
                .toList();
    }

    @Transactional
    public QuestOccurrenceResponse createAdHocDailyQuest(Long userId, CreateDailyQuestRequest req) {
        User user = getUser(userId);
        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);
        ZoneId zone = cycleTimeService.resolveZone(user, settings);
        LocalTime resetTime = cycleTimeService.resolveResetTime(settings);
        LocalDate targetDate = req.scheduledDate() != null
                ? req.scheduledDate()
                : cycleTimeService.getCurrentCycleDate(zone, resetTime, Instant.now());

        TaskCategory category = taskCategoryRepository.findAccessibleById(req.categoryId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task category not found."));

        Task task = taskRepository.save(Task.builder()
                .user(user)
                .category(category)
                .title(req.title().trim())
                .description(req.description())
                .taskType(TaskType.POSITIVE)
                .priority(req.priority() != null ? req.priority() : Priority.MEDIUM)
                .difficulty(req.difficulty() != null ? req.difficulty() : Difficulty.MEDIUM)
                .frequency(Frequency.ONCE)
                .estimatedMinutes(req.estimatedMinutes())
                .xpReward(req.xpReward())
                .xpPenalty(req.xpPenalty())
                .lateRewardMultiplier(new BigDecimal("0.50"))
                .startDate(targetDate)
                .endDate(targetDate)
                .deadlineTime(req.deadlineTime())
                .isActive(true)
                .build());

        QuestOccurrence occ = spawnOccurrenceIfAbsent(task, targetDate, zone, resetTime);
        return toResponse(occ, null);
    }

    @Transactional
    public QuestActionResponse completePositiveQuest(Long userId, Long occurrenceId) {
        QuestOccurrence occ = occurrenceRepository.findByIdAndUserId(occurrenceId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Quest occurrence not found."));
        Task task = occ.getTask();

        if (task.getTaskType() != TaskType.POSITIVE) {
            throw new BusinessRuleException("Negative habits must be resolved via the habit check-in endpoint.");
        }
        if (occ.getStatus() == OccurrenceStatus.COMPLETED) {
            throw new BusinessRuleException("Quest is already completed.");
        }
        if (occ.getStatus() == OccurrenceStatus.CANCELLED || occ.getStatus() == OccurrenceStatus.MISSED) {
            throw new BusinessRuleException("Cannot complete a quest with status: " + occ.getStatus());
        }

        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);
        ZoneId zone = cycleTimeService.resolveZone(occ.getUser(), settings);
        LocalTime resetTime = cycleTimeService.resolveResetTime(settings);
        Instant now = Instant.now();

        boolean late = cycleTimeService.isPastDeadline(occ, task, zone, resetTime, now);
        int rewardXp = late
                ? BigDecimal.valueOf(task.getXpReward())
                .multiply(task.getLateRewardMultiplier())
                .setScale(0, RoundingMode.HALF_UP)
                .intValue()
                : task.getXpReward();

        String desc = late
                ? "Completed late: " + task.getTitle()
                : "Completed: " + task.getTitle();

        XpMutationResult xpResult = xpLedgerService.applyXpChange(
                userId,
                task,
                occ,
                TransactionType.POSITIVE_QUEST_REWARD,
                rewardXp,
                desc,
                "POS_REWARD:OCC_" + occ.getId(),
                occ.getScheduledDate()
        );

        occ.setStatus(OccurrenceStatus.COMPLETED);
        occ.setCompletedAt(now);
        occ.setXpAwarded(Math.max(0, xpResult.actualXpDelta()));
        occ.setProcessedAt(now);
        occurrenceRepository.save(occ);

        eventPublisher.publishEvent(new QuestCompletedEvent(userId, occ.getId(), occ.getScheduledDate()));
        return new QuestActionResponse(toResponse(occ, null), xpResult);
    }

    @Transactional
    public QuestOccurrenceResponse startQuest(Long userId, Long occurrenceId) {
        QuestOccurrence occ = occurrenceRepository.findByIdAndUserId(occurrenceId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Quest occurrence not found."));
        if (occ.getTask().getTaskType() != TaskType.POSITIVE || occ.getStatus() != OccurrenceStatus.PENDING) {
            throw new BusinessRuleException("Only PENDING positive quests can be marked IN_PROGRESS.");
        }
        occ.setStatus(OccurrenceStatus.IN_PROGRESS);
        return toResponse(occurrenceRepository.save(occ), null);
    }

    @Transactional
    public QuestOccurrenceResponse cancelPositiveQuest(Long userId, Long occurrenceId) {
        QuestOccurrence occ = occurrenceRepository.findByIdAndUserId(occurrenceId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Quest occurrence not found."));
        if (occ.getTask().getTaskType() != TaskType.POSITIVE) {
            throw new BusinessRuleException("Use EXCUSED status for negative habits instead of cancelling.");
        }
        if (occ.getStatus() != OccurrenceStatus.PENDING && occ.getStatus() != OccurrenceStatus.IN_PROGRESS) {
            throw new BusinessRuleException("Only active quests can be cancelled before settlement.");
        }
        occ.setStatus(OccurrenceStatus.CANCELLED);
        occ.setProcessedAt(Instant.now());
        return toResponse(occurrenceRepository.save(occ), null);
    }

    public void spawnActiveRecurringTasksForDate(Long userId, LocalDate cycleDate, ZoneId zone, LocalTime resetTime) {
        List<Task> tasks = taskRepository.findActiveRecurringTasksForDate(
                userId, List.of(Frequency.DAILY, Frequency.WEEKLY), cycleDate
        );
        for (Task task : tasks) {
            boolean shouldSpawn = task.getFrequency() == Frequency.DAILY
                    || task.getStartDate().getDayOfWeek() == cycleDate.getDayOfWeek();
            if (shouldSpawn) {
                spawnOccurrenceIfAbsent(task, cycleDate, zone, resetTime);
            }
        }
    }

    public QuestOccurrenceResponse toResponse(QuestOccurrence occ, HabitCheckin checkin) {
        Task task = occ.getTask();
        TaskCategory cat = task.getCategory();
        return new QuestOccurrenceResponse(
                occ.getId(),
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getTaskType(),
                cat.getName(),
                cat.getIcon(),
                cat.getColor(),
                task.getPriority(),
                task.getDifficulty(),
                task.getFrequency(),
                task.getEstimatedMinutes(),
                task.getXpReward(),
                task.getXpPenalty(),
                occ.getScheduledDate(),
                task.getDeadlineTime(),
                occ.getCycleStartAt(),
                occ.getCycleEndAt(),
                occ.getStatus(),
                occ.getCompletedAt(),
                occ.getXpAwarded(),
                occ.getXpDeducted(),
                checkin != null ? checkin.getId() : null,
                checkin != null ? checkin.getCheckinStatus() : null,
                checkin != null ? checkin.getNotes() : null,
                checkin != null ? checkin.getCheckedAt() : null
        );
    }

    private User getUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
    }
}