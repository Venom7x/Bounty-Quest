package com.bountyquest.dto.quest;

public record QuestActionResponse(
        QuestOccurrenceResponse occurrence,
        XpMutationResult xpResult
) {
}
