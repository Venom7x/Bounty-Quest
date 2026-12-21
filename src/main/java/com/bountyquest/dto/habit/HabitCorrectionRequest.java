package com.bountyquest.dto.habit;

import com.bountyquest.enums.CheckinStatus;
import jakarta.validation.constraints.NotNull;

public record HabitCorrectionRequest(
        @NotNull(message = "Corrected status is required") CheckinStatus newStatus,
        String notes
) {
}
