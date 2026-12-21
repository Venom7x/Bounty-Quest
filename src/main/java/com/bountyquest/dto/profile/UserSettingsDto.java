package com.bountyquest.dto.profile;

import com.bountyquest.enums.MissingCheckinPolicy;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

public record UserSettingsDto(
        @NotBlank String theme,
        @NotBlank String timezone,
        @NotNull @Min(1) @Max(100) Integer dailyGoal,
        @NotNull MissingCheckinPolicy missingCheckinPolicy,
        @NotNull Boolean strictNegativeStreak,
        @NotNull LocalTime cycleResetTime,
        @NotNull Boolean notificationEnabled,
        @NotNull Boolean soundEnabled
) {
}
