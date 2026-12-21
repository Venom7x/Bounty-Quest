package com.bountyquest.dto.xp;

public record XpMutationResult(
        boolean applied,
        int actualXpDelta,
        int previousLevel,
        int newLevel,
        String previousRank,
        String newRank,
        String levelEvent, // NONE, UP, DOWN
        long newXpBalance,
        long xpIntoCurrentLevel,
        int xpRequiredForNextLevel
) {}
