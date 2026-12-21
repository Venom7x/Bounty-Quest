// UserProfileResponse.java
package com.bountyquest.dto.profile;

import java.time.Instant;

public record UserProfileResponse(
        Long userId,
        String username,
        String email,
        String avatarUrl,
        String timezone,
        Integer currentLevel,
        String rankName,
        Long xpBalance,
        Long xpIntoCurrentLevel,
        Integer xpRequiredForNextLevel,
        Double levelProgressPercent,
        Long lifetimeXpEarned,
        Long lifetimeXpLost,
        Integer currentStreak,
        Integer longestStreak,
        Instant joinedAt
) {}
