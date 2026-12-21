package com.bountyquest.service;

import com.bountyquest.entity.QuestOccurrence;
import com.bountyquest.entity.Task;
import com.bountyquest.entity.User;
import com.bountyquest.entity.UserSettings;
import org.springframework.stereotype.Service;

import java.time.*;

@Service
public class CycleTimeService {

    public static final LocalTime DEFAULT_RESET_TIME = LocalTime.of(5, 30);
    public static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Kolkata");

    public ZoneId resolveZone(User user, UserSettings settings) {
        String tz = (settings != null && settings.getTimezone() != null)
                ? settings.getTimezone()
                : (user != null && user.getTimezone() != null ? user.getTimezone() : DEFAULT_ZONE.getId());
        return ZoneId.of(tz);
    }

    public LocalTime resolveResetTime(UserSettings settings) {
        return (settings != null && settings.getCycleResetTime() != null)
                ? settings.getCycleResetTime()
                : DEFAULT_RESET_TIME;
    }

    /**
     * If local time is before 05:30 AM, the active cycle still belongs to yesterday's date.
     */
    public LocalDate getCurrentCycleDate(ZoneId zone, LocalTime resetTime, Instant now) {
        ZonedDateTime localNow = now.atZone(zone);
        return localNow.toLocalTime().isBefore(resetTime)
                ? localNow.toLocalDate().minusDays(1)
                : localNow.toLocalDate();
    }

    public Instant getCycleStartInstant(LocalDate cycleDate, ZoneId zone, LocalTime resetTime) {
        return ZonedDateTime.of(cycleDate, resetTime, zone).toInstant();
    }

    public Instant getCycleEndInstant(LocalDate cycleDate, ZoneId zone, LocalTime resetTime) {
        return ZonedDateTime.of(cycleDate.plusDays(1), resetTime, zone)
                .minusSeconds(1)
                .toInstant();
    }

    /**
     * Checks if completion happened after the task's configured deadline_time inside its cycle.
     */
    public boolean isPastDeadline(QuestOccurrence occurrence, Task task, ZoneId zone, LocalTime resetTime, Instant now) {
        if (now.isAfter(occurrence.getCycleEndAt())) {
            return true;
        }
        if (task.getDeadlineTime() == null) {
            return false;
        }
        LocalTime deadline = task.getDeadlineTime();
        LocalDate deadlineDate = deadline.isBefore(resetTime)
                ? occurrence.getScheduledDate().plusDays(1)
                : occurrence.getScheduledDate();
        Instant deadlineInstant = ZonedDateTime.of(deadlineDate, deadline, zone).toInstant();
        return now.isAfter(deadlineInstant);
    }
}