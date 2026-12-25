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
    public QuestActionResponse undoCompleteQuest(Long userId, Long occurrenceId) {
        QuestOccurrence occurrence = occurrenceRepository
                .findByIdAndUserId(occurrenceId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Quest occurrence not found."));

        if (occurrence.getTask().getTaskType() != TaskType.POSITIVE) {
            throw new BusinessRuleException("Negative habits must be corrected via the habit correction endpoint.");
        }
        if (occurrence.getStatus() != OccurrenceStatus.COMPLETED) {
            throw new BusinessRuleException("Only completed quests can be undone.");
        }

        User user = occurrence.getUser();
        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);
        LocalDate currentCycleDate = cycleTimeService.getCurrentCycleDate(
                cycleTimeService.resolveZone(user, settings),
                cycleTimeService.resolveResetTime(settings),
                Instant.now()
        );

        if (!occurrence.getScheduledDate().equals(currentCycleDate)) {
            throw new BusinessRuleException("Past settled cycles cannot be undone.");
        }

        Integer awardedXp = occurrence.getXpAwarded();
        int xpToReverse = awardedXp != null ? awardedXp : 0;
        String reversalKey = "POS_UNDO:OCC_" + occurrenceId + ":" + Instant.now().toEpochMilli();

        XpMutationResult xpResult = xpLedgerService.applyXpChange(
                userId,
                occurrence.getTask(),
                occurrence,
                TransactionType.REVERSAL,
                -xpToReverse,
                "Undid Quest Completion: " + occurrence.getTask().getTitle(),
                reversalKey,
                currentCycleDate
        );

        occurrence.setStatus(OccurrenceStatus.PENDING);
        occurrence.setCompletedAt(null);
        occurrence.setProcessedAt(null);
        occurrence.setXpAwarded(0);
        occurrenceRepository.save(occurrence);

        return new QuestActionResponse(toResponse(occurrence, null), xpResult);
    }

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

        if (targetDate.equals(currentCycleDate)) {
            spawnActiveRecurringTasksForDate(userId, targetDate, zone, resetTime);
        }

        List<QuestOccurrence> occurrences = occurrenceRepository.findByUserIdAndDateWithTask(userId, targetDate);
        Map<Long, HabitCheckin> checkinsByOccId = habitCheckinRepository.findByUserIdAndDate(userId, targetDate)
                .stream()
                .collect(Collectors.toMap(hc -> hc.getOccurrence().getId(), Function.identity(), (a, b) -> a));

        return occurrences.stream()
                .map(occurrence -> toResponse(occurrence, checkinsByOccId.get(occurrence.getId())))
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
                .map(occurrence -> toResponse(occurrence, null))
                .toList();
    }

    @Transactional
    public QuestOccurrenceResponse createAdHocDailyQuest(Long userId, CreateDailyQuestRequest request) {
        User user = getUser(userId);
        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);
        ZoneId zone = cycleTimeService.resolveZone(user, settings);
        LocalTime resetTime = cycleTimeService.resolveResetTime(settings);
        LocalDate targetDate = request.scheduledDate() != null
                ? request.scheduledDate()
                : cycleTimeService.getCurrentCycleDate(zone, resetTime, Instant.now());

        TaskCategory category = taskCategoryRepository.findAccessibleById(request.categoryId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task category not found."));

        Task task = taskRepository.save(Task.builder()
                .user(user)
                .category(category)
                .title(request.title().trim())
                .description(request.description())
                .taskType(TaskType.POSITIVE)
                .priority(request.priority() != null ? request.priority() : Priority.MEDIUM)
                .difficulty(request.difficulty() != null ? request.difficulty() : Difficulty.MEDIUM)
                .frequency(Frequency.ONCE)
                .estimatedMinutes(request.estimatedMinutes())
                .xpReward(request.xpReward())
                .xpPenalty(request.xpPenalty())
                .lateRewardMultiplier(new BigDecimal("0.50"))
                .startDate(targetDate)
                .endDate(targetDate)
                .deadlineTime(request.deadlineTime())
                .isActive(true)
                .build());

        QuestOccurrence occurrence = spawnOccurrenceIfAbsent(task, targetDate, zone, resetTime);
        return toResponse(occurrence, null);
    }

    @Transactional
    public QuestActionResponse completePositiveQuest(Long userId, Long occurrenceId) {
        QuestOccurrence occurrence = occurrenceRepository.findByIdAndUserId(occurrenceId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Quest occurrence not found."));
        Task task = occurrence.getTask();

        if (task.getTaskType() != TaskType.POSITIVE) {
            throw new BusinessRuleException("Negative habits must be resolved via the habit check-in endpoint.");
        }
        if (occurrence.getStatus() == OccurrenceStatus.COMPLETED) {
            throw new BusinessRuleException("Quest is already completed.");
        }
        if (occurrence.getStatus() == OccurrenceStatus.CANCELLED || occurrence.getStatus() == OccurrenceStatus.MISSED) {
            throw new BusinessRuleException("Cannot complete a quest with status: " + occurrence.getStatus());
        }

        UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);
        ZoneId zone = cycleTimeService.resolveZone(occurrence.getUser(), settings);
        LocalTime resetTime = cycleTimeService.resolveResetTime(settings);
        Instant now = Instant.now();

        boolean isLate = cycleTimeService.isPastDeadline(occurrence, task, zone, resetTime, now);
        int rewardXp = isLate
                ? BigDecimal.valueOf(task.getXpReward())
                .multiply(task.getLateRewardMultiplier())
                .setScale(0, RoundingMode.HALF_UP)
                .intValue()
                : task.getXpReward();

        String description = isLate
                ? "Completed late: " + task.getTitle()
                : "Completed: " + task.getTitle();

        String rewardKey = "POS_REWARD:OCC_" + occurrence.getId() + ":" + now.toEpochMilli();

        XpMutationResult xpResult = xpLedgerService.applyXpChange(
                userId,
                task,
                occurrence,
                TransactionType.POSITIVE_QUEST_REWARD,
                rewardXp,
                description,
                rewardKey,
                occurrence.getScheduledDate()
        );

        occurrence.setStatus(OccurrenceStatus.COMPLETED);
        occurrence.setCompletedAt(now);
        occurrence.setXpAwarded(Math.max(0, xpResult.actualXpDelta()));
        occurrence.setProcessedAt(now);
        occurrenceRepository.save(occurrence);

        eventPublisher.publishEvent(new QuestCompletedEvent(userId, occurrence.getId(), occurrence.getScheduledDate()));
        return new QuestActionResponse(toResponse(occurrence, null), xpResult);
    }

    @Transactional
    public QuestOccurrenceResponse startQuest(Long userId, Long occurrenceId) {
        QuestOccurrence occurrence = occurrenceRepository.findByIdAndUserId(occurrenceId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Quest occurrence not found."));
        if (occurrence.getTask().getTaskType() != TaskType.POSITIVE || occurrence.getStatus() != OccurrenceStatus.PENDING) {
            throw new BusinessRuleException("Only PENDING positive quests can be marked IN_PROGRESS.");
        }
        occurrence.setStatus(OccurrenceStatus.IN_PROGRESS);
        return toResponse(occurrenceRepository.save(occurrence), null);
    }

    @Transactional
    public QuestOccurrenceResponse cancelPositiveQuest(Long userId, Long occurrenceId) {
        QuestOccurrence occurrence = occurrenceRepository.findByIdAndUserId(occurrenceId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Quest occurrence not found."));
        if (occurrence.getTask().getTaskType() != TaskType.POSITIVE) {
            throw new BusinessRuleException("Use EXCUSED status for negative habits instead of cancelling.");
        }
        if (occurrence.getStatus() != OccurrenceStatus.PENDING && occurrence.getStatus() != OccurrenceStatus.IN_PROGRESS) {
            throw new BusinessRuleException("Only active quests can be cancelled before settlement.");
        }
        occurrence.setStatus(OccurrenceStatus.CANCELLED);
        occurrence.setProcessedAt(Instant.now());
        return toResponse(occurrenceRepository.save(occurrence), null);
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

    public QuestOccurrenceResponse toResponse(QuestOccurrence occurrence, HabitCheckin checkin) {
        Task task = occurrence.getTask();
        TaskCategory category = task.getCategory();
        return new QuestOccurrenceResponse(
                occurrence.getId(),
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.getTaskType(),
                category.getName(),
                category.getIcon(),
                category.getColor(),
                task.getPriority(),
                task.getDifficulty(),
                task.getFrequency(),
                task.getEstimatedMinutes(),
                task.getXpReward(),
                task.getXpPenalty(),
                occurrence.getScheduledDate(),
                task.getDeadlineTime(),
                occurrence.getCycleStartAt(),
                occurrence.getCycleEndAt(),
                occurrence.getStatus(),
                occurrence.getCompletedAt(),
                occurrence.getXpAwarded(),
                occurrence.getXpDeducted(),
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