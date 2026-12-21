package com.bountyquest.service;

import com.bountyquest.dto.xp.XpMutationResult;
import com.bountyquest.entity.*;
import com.bountyquest.enums.TransactionType;
import com.bountyquest.event.GameplayEvents.XpChangedEvent;
import com.bountyquest.exception.ResourceNotFoundException;
import com.bountyquest.repository.PlayerProfileRepository;
import com.bountyquest.repository.XpTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class XpLedgerService {

    private final PlayerProfileRepository playerProfileRepository;
    private final XpTransactionRepository xpTransactionRepository;
    private final LevelingService levelingService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public XpMutationResult applyXpChange(
            Long userId,
            Task task,
            QuestOccurrence occurrence,
            TransactionType transactionType,
            int requestedSignedXp,
            String description,
            String idempotencyKey,
            LocalDate cycleDate
    ) {
        PlayerProfile profile = playerProfileRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Player profile not found."));

        LevelRequirement previousLevelReq = levelingService.getByLevel(profile.getCurrentLevel());

        // Idempotency guard: never apply the same XP key twice
        if (requestedSignedXp == 0 || xpTransactionRepository.existsByIdempotencyKey(idempotencyKey)) {
            return buildNoOpResult(profile, previousLevelReq);
        }

        int actualDelta = requestedSignedXp;
        String finalDescription = description;

        // Enforce non-negative XP floor and record actual deducted amount
        if (requestedSignedXp < 0) {
            long maxDeductible = profile.getXpBalance();
            int actualDeduction = (int) Math.min(maxDeductible, Math.abs((long) requestedSignedXp));
            actualDelta = -actualDeduction;

            if (actualDelta == 0) {
                // Balance already at 0; skip inserting 0-XP row (respects DB CHECK xp_amount <> 0)
                return buildNoOpResult(profile, previousLevelReq);
            }
            if (actualDeduction < Math.abs(requestedSignedXp)) {
                finalDescription = String.format("%s (%d XP configured; %d XP deducted to 0 floor)",
                        description, Math.abs(requestedSignedXp), actualDeduction);
            }
        }

        // 1. Append immutable ledger entry
        xpTransactionRepository.save(XpTransaction.builder()
                .user(profile.getUser())
                .task(task)
                .occurrence(occurrence)
                .transactionType(transactionType)
                .xpAmount(actualDelta)
                .description(truncate(finalDescription, 255))
                .idempotencyKey(idempotencyKey)
                .cycleDate(cycleDate)
                .build());

        // 2. Update XP balance & lifetime counters
        long newBalance = Math.max(0L, profile.getXpBalance() + actualDelta);
        profile.setXpBalance(newBalance);

        if (transactionType == TransactionType.REVERSAL) {
            if (actualDelta > 0) {
                profile.setLifetimeXpLost(Math.max(0L, profile.getLifetimeXpLost() - actualDelta));
            } else {
                profile.setLifetimeXpEarned(Math.max(0L, profile.getLifetimeXpEarned() - Math.abs(actualDelta)));
            }
        } else if (actualDelta > 0) {
            profile.setLifetimeXpEarned(profile.getLifetimeXpEarned() + actualDelta);
        } else {
            profile.setLifetimeXpLost(profile.getLifetimeXpLost() + Math.abs(actualDelta));
        }

        // 3. Deterministically recalculate RPG level & rank
        LevelRequirement newLevelReq = levelingService.resolveLevelForXp(newBalance);
        int oldLevel = previousLevelReq.getLevel();
        int newLevel = newLevelReq.getLevel();
        profile.setCurrentLevel(newLevel);
        playerProfileRepository.save(profile);

        String levelEvent = newLevel > oldLevel ? "UP" : (newLevel < oldLevel ? "DOWN" : "NONE");

        // Notify listeners (e.g., Level 10 / 25 / 50 achievements in Part 4)
        if (actualDelta > 0) {
            eventPublisher.publishEvent(new XpChangedEvent(userId, newLevel, cycleDate));
        }

        long xpIntoLevel = Math.max(0L, newBalance - newLevelReq.getCumulativeXpStart());
        return new XpMutationResult(
                true,
                actualDelta,
                oldLevel,
                newLevel,
                previousLevelReq.getRankName(),
                newLevelReq.getRankName(),
                levelEvent,
                newBalance,
                xpIntoLevel,
                newLevelReq.getRequiredXp()
        );
    }

    private XpMutationResult buildNoOpResult(PlayerProfile profile, LevelRequirement levelReq) {
        long xpIntoLevel = Math.max(0L, profile.getXpBalance() - levelReq.getCumulativeXpStart());
        return new XpMutationResult(
                false,
                0,
                levelReq.getLevel(),
                levelReq.getLevel(),
                levelReq.getRankName(),
                levelReq.getRankName(),
                "NONE",
                profile.getXpBalance(),
                xpIntoLevel,
                levelReq.getRequiredXp()
        );
    }

    private String truncate(String text, int maxLen) {
        return text.length() <= maxLen ? text : text.substring(0, maxLen - 3) + "...";
    }
}