package com.bountyquest.dto.task;

public record CategoryDto(
        Long id,
        String name,
        String description,
        String icon,
        String color,
        boolean systemDefault
) {}
