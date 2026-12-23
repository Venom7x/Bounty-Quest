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
import java.util.concurrent.atomic.AtomicBoolean;

@Component
@RequiredArgsConstructor
@Slf4j
public class DailyCycleScheduler {

    private final AtomicBoolean running = new AtomicBoolean(false);

    private final UserRepository userRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final DailyProcessingLogRepository processingLogRepository;
    private final QuestOccurrenceRepository occurrenceRepository;
    private final CycleTimeService cycleTimeService;
    private final DailyCycleProcessorService processorService;
    private final DailyCycleFailureLogger failureLogger;

    /**
     * Exact 05:30 AM IST daily settlement trigger.
     */
    @Scheduled(cron = "0 30 5 * * *", zone = "${bounty.scheduler.default-timezone:Asia/Kolkata}")
    public void runDefaultIstDailyCycle() {
        log.info("Triggered 05:30 AM Asia/Kolkata daily cycle settlement.");
        processAllPendingCycles();
    }

    /**
     * 15-minute multi-timezone sweep and automatic retry for FAILED cycles.
     */
    @Scheduled(cron = "0 0/15 * * * *")
    public void runMultiTimezoneSweepAndRetries() {
        processAllPendingCycles();
    }

    /**
     * Finds and processes all unprocessed completed daily cycles in strict chronological order.
     */
    public void processAllPendingCycles() {
        if (!running.compareAndSet(false, true)) {
            log.debug("Daily cycle sweep already in progress; skipping overlapping trigger.");
            return;
        }

        try {
            Instant now = Instant.now();

            // 1. Retry any previously FAILED cycles first in chronological order
            List<DailyProcessingLog> failedLogs =
                    processingLogRepository.findByProcessingStatusOrderByCycleDateAsc(ProcessingStatus.FAILED);
            for (DailyProcessingLog failed : failedLogs) {
                executeSafely(failed.getUser().getId(), failed.getCycleDate());
            }

            // 2. Process all active users' completed cycles chronologically
            List<User> activeUsers = userRepository.findAllByIsActiveTrue();
            for (User user : activeUsers) {
                UserSettings settings = userSettingsRepository.findByUserId(user.getId()).orElse(null);
                ZoneId zone = cycleTimeService.resolveZone(user, settings);
                LocalTime resetTime = cycleTimeService.resolveResetTime(settings);

                LocalDate currentCycleDate = cycleTimeService.getCurrentCycleDate(zone, resetTime, now);
                LocalDate latestCompletedCycle = currentCycleDate.minusDays(1);

                LocalDate firstDateToProcess = determineStartDate(user, zone, resetTime, latestCompletedCycle);
                if (firstDateToProcess == null || firstDateToProcess.isAfter(latestCompletedCycle)) {
                    continue;
                }

                // Chronological catch-up loop (e.g., D-3 -> D-2 -> D-1)
                for (LocalDate date = firstDateToProcess; !date.isAfter(latestCompletedCycle); date = date.plusDays(1)) {
                    executeSafely(user.getId(), date);
                }
            }
        } finally {
            running.set(false);
        }
    }

    private LocalDate determineStartDate(
            User user, ZoneId zone, LocalTime resetTime, LocalDate latestCompletedCycle) {
        var lastCompletedOpt = processingLogRepository
                .findTopByUserIdAndProcessingStatusOrderByCycleDateDesc(user.getId(), ProcessingStatus.COMPLETED);

        if (lastCompletedOpt.isPresent()) {
            return lastCompletedOpt.get().getCycleDate().plusDays(1);
        }

        // First-ever settlement for this user: start from earliest occurrence or account creation cycle
        LocalDate earliestOccurrence = occurrenceRepository
                .findEarliestScheduledDateByUserId(user.getId())
                .orElse(null);
        LocalDate createdCycle = cycleTimeService.getCurrentCycleDate(zone, resetTime, user.getCreatedAt());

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