package com.bountyquest.dto.auth;

public record AuthResponse(
        String token,
        String tokenType,
        Long userId,
        String username,
        String email,
        String avatarUrl,
        String timezone,
        Integer currentLevel,
        String rankName,
        Long xpBalance
) {
}
