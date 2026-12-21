package com.bountyquest.dto.profile;

public record ChangePasswordRequest(
        @NotBlank(message = "Current password is required")
        String currentPassword,

        @NotBlank(message = "New password is required")
        @Size(min = 8, max = 72, message = "New password must be at least 8 characters")
        String newPassword
) {
}
