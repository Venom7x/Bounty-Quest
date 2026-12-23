package com.bountyquest.dto.achievement;

import com.bountyquest.enums.AchievementType;
import java.time.Instant;

public record AchievementResponse(
        Long id,
        String code,
        String name,
        String description,
        String icon,
        AchievementType achievementType,
        Integer xpBonus,
        boolean unlocked,
        Instant unlockedAt
) {}