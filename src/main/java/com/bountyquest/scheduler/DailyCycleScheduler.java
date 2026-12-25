package com.bountyquest.scheduler;

import com.bountyquest.entity.DailyProcessingLog;
import com.bountyquest.entity.User;
import com.bountyquest.entity.UserSettings;
import com.bountyquest.enums.ProcessingStatus;
import com.bountyquest.repository.DailyProcessingLogRepository;
import com.bountyquest.repository.QuestOccurrenceRepository;
import com.bountyquest.repository.UserRepository;
import com.bountyquest.repository.UserSettingsRepository;
import com.bountyquest.service.CycleTimeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
@RequiredArgsConstructor
@Slf4j
public class DailyCycleScheduler {

    private final AtomicBoolean sweepRunning = new AtomicBoolean(false);
    private final Set<Long> activeUserLocks = ConcurrentHashMap.newKeySet();

    private final UserRepository userRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final DailyProcessingLogRepository processingLogRepository;
    private final QuestOccurrenceRepository occurrenceRepository;
    private final CycleTimeService cycleTimeService;
    private final DailyCycleProcessorService processorService;
    private final DailyCycleFailureLogger failureLogger;

    @Scheduled(cron = "0 30 5 * * *", zone = "${bounty.scheduler.default-timezone:Asia/Kolkata}")
    public void runDefaultIstDailyCycle() {
        log.info("Triggered exact 05:30 AM Asia/Kolkata daily cycle settlement.");
        processAllPendingCycles();
    }

    @Scheduled(cron = "0 * * * * *")
    public void runPerMinuteCycleCheck() {
        processAllPendingCycles();
    }

    public void processAllPendingCycles() {
        if (!sweepRunning.compareAndSet(false, true)) {
            return;
        }
        try {
            List<DailyProcessingLog> failedLogs = processingLogRepository
                    .findByProcessingStatusWithUserOrderByCycleDateAsc(ProcessingStatus.FAILED);
            for (DailyProcessingLog failedLog : failedLogs) {
                executeSafely(failedLog.getUser().getId(), failedLog.getCycleDate());
            }

            List<User> activeUsers = userRepository.findAllByIsActiveTrue();
            for (User activeUser : activeUsers) {
                catchUpUser(activeUser.getId());
            }
        } catch (Exception ex) {
            log.error("Daily cycle sweep aborted unexpectedly: {}", ex.getMessage(), ex);
        } finally {
            sweepRunning.set(false);
        }
    }

    public void catchUpUser(Long userId) {
        if (!activeUserLocks.add(userId)) {
            return;
        }
        try {
            User user = userRepository.findById(userId).orElse(null);
            if (user == null || !Boolean.TRUE.equals(user.getIsActive())) {
                return;
            }

            UserSettings settings = userSettingsRepository.findByUserId(userId).orElse(null);
            ZoneId userZone = cycleTimeService.resolveZone(user, settings);
            LocalTime resetTime = cycleTimeService.resolveResetTime(settings);

            LocalDate currentCycleDate = cycleTimeService.getCurrentCycleDate(userZone, resetTime, Instant.now());
            LocalDate latestCompletedCycle = currentCycleDate.minusDays(1);

            if (processingLogRepository.existsByUserIdAndCycleDateAndProcessingStatus(
                    userId, latestCompletedCycle, ProcessingStatus.COMPLETED)) {
                return;
            }

            LocalDate firstDateToProcess = determineStartDate(user, userZone, resetTime, latestCompletedCycle);
            if (firstDateToProcess == null || firstDateToProcess.isAfter(latestCompletedCycle)) {
                return;
            }

            log.info("Settling pending cycles for user {} from {} to {} (zone={}, resetTime={})",
                    userId, firstDateToProcess, latestCompletedCycle, userZone, resetTime);

            for (LocalDate cycleDate = firstDateToProcess;
                 !cycleDate.isAfter(latestCompletedCycle);
                 cycleDate = cycleDate.plusDays(1)) {
                executeSafely(userId, cycleDate);
            }
        } finally {
            activeUserLocks.remove(userId);
        }
    }

    private LocalDate determineStartDate(
            User user, ZoneId userZone, LocalTime resetTime, LocalDate latestCompletedCycle) {
        var lastCompletedOpt = processingLogRepository
                .findTopByUserIdAndProcessingStatusOrderByCycleDateDesc(user.getId(), ProcessingStatus.COMPLETED);

        if (lastCompletedOpt.isPresent()) {
            return lastCompletedOpt.get().getCycleDate().plusDays(1);
        }

        LocalDate earliestOccurrence = occurrenceRepository
                .findEarliestScheduledDateByUserId(user.getId())
                .orElse(null);
        Instant createdAt = user.getCreatedAt() != null ? user.getCreatedAt() : Instant.now();
        LocalDate createdCycle = cycleTimeService.getCurrentCycleDate(userZone, resetTime, createdAt);

        LocalDate candidate = (earliestOccurrence != null && earliestOccurrence.isBefore(createdCycle))
                ? earliestOccurrence
                : createdCycle;

        return candidate.isAfter(latestCompletedCycle) ? null : candidate;
    }

    private void executeSafely(Long userId, LocalDate cycleDate) {
        try {
            processorService.processUserCycle(userId, cycleDate);
        } catch (Exception ex) {
            log.error("Failed processing cycle {} for user {}: {}", cycleDate, userId, ex.getMessage(), ex);
            failureLogger.recordFailure(userId, cycleDate, ex.getMessage());
        }
    }
}