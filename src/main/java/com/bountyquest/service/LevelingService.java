package com.bountyquest.service;

import com.bountyquest.config.LevelingProperties;
import com.bountyquest.dto.xp.LevelProgressResponse;
import com.bountyquest.entity.LevelRequirement;
import com.bountyquest.entity.PlayerProfile;
import com.bountyquest.exception.BusinessRuleException;
import com.bountyquest.repository.LevelRequirementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LevelingService {

    private final LevelRequirementRepository levelRequirementRepository;
    private final LevelingProperties levelingProperties;

    /**
     * Resolves the exact level row for a given total XP balance.
     * Automatically extends level_requirements beyond the highest seeded level if needed.
     */
    @Transactional
    public LevelRequirement resolveLevelForXp(long xpBalance) {
        long safeXp = Math.max(0L, xpBalance);
        ensureCurveCoversXp(safeXp);

        return levelRequirementRepository
                .findTopByCumulativeXpStartLessThanEqualOrderByLevelDesc(safeXp)
                .orElseThrow(() -> new BusinessRuleException("Level 1 requirement is missing from level_requirements."));
    }

    @Transactional(readOnly = true)
    public LevelRequirement getByLevel(int level) {
        return levelRequirementRepository.findByLevel(level)
                .orElseThrow(() -> new BusinessRuleException("Level configuration missing for level " + level));
    }

    @Transactional(readOnly = true)
    public LevelProgressResponse toProgressResponse(PlayerProfile profile) {
        LevelRequirement req = getByLevel(profile.getCurrentLevel());
        long xpIntoLevel = Math.max(0L, profile.getXpBalance() - req.getCumulativeXpStart());
        double progressPct = Math.min(100.0,
                Math.round((xpIntoLevel * 10000.0) / req.getRequiredXp()) / 100.0);

        return new LevelProgressResponse(
                req.getLevel(),
                req.getRankName(),
                profile.getXpBalance(),
                xpIntoLevel,
                req.getRequiredXp(),
                progressPct,
                profile.getLifetimeXpEarned(),
                profile.getLifetimeXpLost()
        );
    }

    private void ensureCurveCoversXp(long xpBalance) {
        LevelRequirement highest = levelRequirementRepository.findTopByOrderByLevelDesc()
                .orElseThrow(() -> new BusinessRuleException("level_requirements table is empty."));

        while (xpBalance >= highest.getCumulativeXpStart() + highest.getRequiredXp()) {
            int nextLevel = highest.getLevel() + 1;
            long nextCumulative = highest.getCumulativeXpStart() + highest.getRequiredXp();
            int nextRequired = (int) (Math.round((highest.getRequiredXp() * levelingProperties.getGrowthFactor()) / 10.0) * 10);
            nextRequired = Math.max(highest.getRequiredXp() + 10, nextRequired);

            highest = levelRequirementRepository.save(LevelRequirement.builder()
                    .level(nextLevel)
                    .requiredXp(nextRequired)
                    .cumulativeXpStart(nextCumulative)
                    .rankName(resolveRankName(nextLevel))
                    .build());
        }
    }

    public String resolveRankName(int level) {
        if (level <= 5) return "Novice";
        if (level <= 10) return "Adventurer";
        if (level <= 15) return "Warrior";
        if (level <= 20) return "Elite";
        if (level <= 30) return "Master";
        if (level <= 40) return "Grandmaster";
        if (level <= 50) return "Legend";
        return "Mythic";
    }
}