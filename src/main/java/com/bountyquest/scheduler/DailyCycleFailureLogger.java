package com.bountyquest.scheduler;

import com.bountyquest.entity.DailyProcessingLog;
import com.bountyquest.entity.User;
import com.bountyquest.enums.ProcessingStatus;
import com.bountyquest.repository.DailyProcessingLogRepository;
import com.bountyquest.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class DailyCycleFailureLogger {

    private final DailyProcessingLogRepository processingLogRepository;
    private final UserRepository userRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long userId, LocalDate cycleDate, String errorMessage) {
        DailyProcessingLog logEntry = processingLogRepository.findByUserIdAndCycleDate(userId, cycleDate)
                .orElseGet(() -> {
                    User user = userRepository.getReferenceById(userId);
                    return DailyProcessingLog.builder()
                            .user(user)
                            .cycleDate(cycleDate)
                            .build();
                });

        logEntry.setProcessingStatus(ProcessingStatus.FAILED);
        logEntry.setErrorMessage(errorMessage);
        logEntry.setCompletedAt(Instant.now());
        processingLogRepository.save(logEntry);
    }
}