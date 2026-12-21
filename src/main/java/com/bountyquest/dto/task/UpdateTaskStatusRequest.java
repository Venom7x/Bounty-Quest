package com.bountyquest.dto.task;

public record UpdateTaskStatusRequest(
        @NotNull Boolean isActive
) {
}
