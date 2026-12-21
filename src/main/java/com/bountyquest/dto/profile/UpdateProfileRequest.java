package com.bountyquest.dto.profile;

public record UpdateProfileRequest(
        @Size(min = 3, max = 50, message = "Username must be between 3 and 50 characters")
        @Pattern(regexp = "^[a-zA-Z0-9_.-]+$", message = "Invalid characters in username")
        String username,

        @Size(max = 500, message = "Avatar URL is too long")
        String avatarUrl,

        String timezone
) {
}
