package com.bountyquest.dto.xp;

public record LevelProgressResponse(
        int currentLevel,
        String rankName,
        long xpBalance,
        long xpIntoCurrentLevel,
        int xpRequiredForNextLevel,
        double progressPercent,
        long lifetimeXpEarned,
        long lifetimeXpLost
) {
}
