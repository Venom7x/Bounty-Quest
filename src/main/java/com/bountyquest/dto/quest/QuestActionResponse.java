package com.bountyquest.dto.quest;

import com.bountyquest.dto.xp.XpMutationResult;

public record QuestActionResponse(
        QuestOccurrenceResponse occurrence,
        XpMutationResult xpResult
) {
}
