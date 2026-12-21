package com.bountyquest.dto.habit;

import com.bountyquest.enums.CheckinStatus;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record HabitCheckinRequest(
        @NotNull(message = "Check-in status is required") CheckinStatus status,
        LocalDate date,
        String notes
) {}
