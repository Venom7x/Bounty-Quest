package com.bountyquest.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class StartupCatchUpRunner {

    private final DailyCycleScheduler dailyCycleScheduler;

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        log.info("Running startup catch-up check for any missed daily cycles during downtime...");
        dailyCycleScheduler.processAllPendingCycles();
    }
}