package com.bountyquest.event;

import com.bountyquest.enums.CheckinStatus;
import java.time.LocalDate;

public final class GameplayEvents {
    private GameplayEvents() {}

    public record XpChangedEvent(Long userId, int newLevel, LocalDate cycleDate) {}
    public record QuestCompletedEvent(Long userId, Long occurrenceId, LocalDate cycleDate) {}
    public record HabitCheckedInEvent(Long userId, Long taskId, CheckinStatus status, LocalDate cycleDate) {}
}