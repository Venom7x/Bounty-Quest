package com.bountyquest.dto.task;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCategoryRequest(
        @NotBlank @Size(max = 60) String name,
        @Size(max = 255) String description,
        @Size(max = 50) String icon,
        @Size(max = 20) String color
) {
}
