package com.bountyquest.dto.task;

import jakarta.validation.constraints.NotNull;

public record UpdateTaskStatusRequest(
        @NotNull Boolean isActive
) {
}
