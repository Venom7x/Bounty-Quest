package com.bountyquest.service;

import com.bountyquest.dto.task.*;
import com.bountyquest.entity.*;
import com.bountyquest.enums.*;
import com.bountyquest.exception.BusinessRuleException;
import com.bountyquest.exception.ResourceNotFoundException;
import com.bountyquest.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TaskService {

    private final UserRepository userRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final TaskCategoryRepository categoryRepository;
    private final TaskRepository taskRepository;
    private final QuestOccurrenceRepository occurrenceRepository;
    private final CycleTimeService cycleTimeService;
    private final QuestOccurrenceService occurrenceService;

    @Transactional(readOnly = true)
    public List<CategoryDto> getCategories(Long userId) {
        return categoryRepository.findAvailableForUser(userId).stream()
                .map(c -> new CategoryDto(c.getId(), c.getName(), c.getDescription(), c.getIcon(), c.getColor(), c.getUser() == null))
                .toList();
    }

    @Transactional
    public CategoryDto createCategory(Long userId, CreateCategoryRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        TaskCategory saved = categoryRepository.save(TaskCategory.builder()
                .user(user)
                .name(req.name().trim())
                .description(req.description())
                .icon(req.icon() != null && !req.icon().isBlank() ? req.icon().trim() : "sparkles")
                .color(req.color() != null && !req.color().isBlank() ? req.color().trim() : "#8B5CF6")
                .build());
        return new CategoryDto(saved.getId(), saved.getName(), saved.getDescription(), saved.getIcon(), saved.getColor(), false);
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> getTasks(Long userId, TaskType taskType) {
        List<Task> tasks = (taskType != null)
                ? taskRepository.findByUserIdAndTaskTypeAndDeletedAtIsNullOrderByCreatedAtDesc(userId, taskType)
                : taskRepository.findByUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(userId);
        return tasks.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public TaskResponse getTaskById(Long userId, Long taskId) {
        Task task = taskRepository.findByIdAndUserIdAndDeletedAtIsNull(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        return toResponse(task);
    }

    @Transactional
    public TaskResponse createTask(Long userId, TaskRequest req) {
        validateDateWindow(req.startDate(), req.endDate());

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        TaskCategory category = categoryRepository.findAccessibleById(req.categoryId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found."));

        BigDecimal lateMultiplier = req.taskType() == TaskType.NEGATIVE
                ? BigDecimal.ZERO
                : (req.lateRewardMultiplier() != null ? req.lateRewardMultiplier() : new BigDecimal("0.50"));

        Task task = taskRepository.save(Task.builder()
                .user(user)
                .category(category)
                .title(req.title().trim())
                .description(req.description())
                .taskType(req.taskType())
                .priority(req.priority() != null ? req.priority() : Priority.MEDIUM)
                .difficulty(req.difficulty() != null ? req.difficulty() : Difficulty.MEDIUM)
                .frequency(req.frequency())
                .estimatedMinutes(req.estimatedMinutes())
                .xpReward(req.xpReward())
                .xpPenalty(req.xpPenalty())
                .lateRewardMultiplier(lateMultiplier)
                .startDate(req.startDate())
                .endDate(req.endDate())
                .deadlineTime(req.deadlineTime())
                .reminderTime(req.reminderTime())
                .isActive(req.isActive() != null ? req.isActive() : true)
                .build());

        // Spawn occurrence immediately if active and scheduled for today's cycle
        if (Boolean.TRUE.equals(task.getIsActive())) {
            UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);
            ZoneId zone = cycleTimeService.resolveZone(user, settings);
            LocalTime resetTime = cycleTimeService.resolveResetTime(settings);
            LocalDate todayCycle = cycleTimeService.getCurrentCycleDate(zone, resetTime, Instant.now());

            boolean inWindow = !task.getStartDate().isAfter(todayCycle)
                    && (task.getEndDate() == null || !task.getEndDate().isBefore(todayCycle));
            if (inWindow) {
                occurrenceService.spawnOccurrenceIfAbsent(task, todayCycle, zone, resetTime);
            }
        }

        return toResponse(task);
    }

    @Transactional
    public TaskResponse updateTask(Long userId, Long taskId, TaskRequest req) {
        validateDateWindow(req.startDate(), req.endDate());

        Task task = taskRepository.findByIdAndUserIdAndDeletedAtIsNull(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        if (task.getTaskType() != req.taskType()) {
            throw new BusinessRuleException("Cannot switch an existing task between POSITIVE and NEGATIVE types.");
        }

        TaskCategory category = categoryRepository.findAccessibleById(req.categoryId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found."));

        task.setCategory(category);
        task.setTitle(req.title().trim());
        task.setDescription(req.description());
        if (req.priority() != null) task.setPriority(req.priority());
        if (req.difficulty() != null) task.setDifficulty(req.difficulty());
        task.setFrequency(req.frequency());
        task.setEstimatedMinutes(req.estimatedMinutes());
        task.setXpReward(req.xpReward());
        task.setXpPenalty(req.xpPenalty());
        if (req.lateRewardMultiplier() != null && task.getTaskType() == TaskType.POSITIVE) {
            task.setLateRewardMultiplier(req.lateRewardMultiplier());
        }
        task.setStartDate(req.startDate());
        task.setEndDate(req.endDate());
        task.setDeadlineTime(req.deadlineTime());
        task.setReminderTime(req.reminderTime());
        if (req.isActive() != null) task.setIsActive(req.isActive());

        return toResponse(taskRepository.save(task));
    }

    @Transactional
    public TaskResponse updateActiveStatus(Long userId, Long taskId, boolean isActive) {
        Task task = taskRepository.findByIdAndUserIdAndDeletedAtIsNull(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));
        task.setIsActive(isActive);
        return toResponse(taskRepository.save(task));
    }

    /**
     * Soft-deletes the task definition and cancels any unsettled occurrences without touching historical records.
     */
    @Transactional
    public void softDeleteTask(Long userId, Long taskId) {
        Task task = taskRepository.findByIdAndUserIdAndDeletedAtIsNull(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found."));

        Instant now = Instant.now();
        task.setIsActive(false);
        task.setDeletedAt(now);
        taskRepository.save(task);

        List<QuestOccurrence> openOccurrences = occurrenceRepository.findByUserIdAndTaskIdAndStatusIn(
                userId, taskId, List.of(OccurrenceStatus.PENDING, OccurrenceStatus.IN_PROGRESS)
        );
        for (QuestOccurrence occ : openOccurrences) {
            occ.setStatus(OccurrenceStatus.CANCELLED);
            occ.setProcessedAt(now);
        }
        occurrenceRepository.saveAll(openOccurrences);
    }

    private void validateDateWindow(LocalDate startDate, LocalDate endDate) {
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new BusinessRuleException("End date cannot be earlier than start date.");
        }
    }

    private TaskResponse toResponse(Task task) {
        TaskCategory cat = task.getCategory();
        return new TaskResponse(
                task.getId(),
                cat.getId(),
                cat.getName(),
                cat.getIcon(),
                cat.getColor(),
                task.getTitle(),
                task.getDescription(),
                task.getTaskType(),
                task.getPriority(),
                task.getDifficulty(),
                task.getFrequency(),
                task.getEstimatedMinutes(),
                task.getXpReward(),
                task.getXpPenalty(),
                task.getLateRewardMultiplier(),
                task.getStartDate(),
                task.getEndDate(),
                task.getDeadlineTime(),
                task.getReminderTime(),
                task.getIsActive(),
                task.getCreatedAt()
        );
    }
}