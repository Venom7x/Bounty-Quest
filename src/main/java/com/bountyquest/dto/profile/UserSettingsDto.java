package com.bountyquest.dto.profile;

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
