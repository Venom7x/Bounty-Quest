package com.bountyquest.controller;

import com.bountyquest.dto.task.*;
import com.bountyquest.enums.TaskType;
import com.bountyquest.security.SecurityUtils;
import com.bountyquest.service.TaskService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @GetMapping("/categories")
    public ResponseEntity<List<CategoryDto>> getCategories() {
        return ResponseEntity.ok(taskService.getCategories(SecurityUtils.getCurrentUserId()));
    }

    @PostMapping("/categories")
    public ResponseEntity<CategoryDto> createCategory(@Valid @RequestBody CreateCategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taskService.createCategory(SecurityUtils.getCurrentUserId(), request));
    }

    @GetMapping("/tasks")
    public ResponseEntity<List<TaskResponse>> getTasks(
            @RequestParam(required = false) TaskType type) {
        return ResponseEntity.ok(taskService.getTasks(SecurityUtils.getCurrentUserId(), type));
    }

    @GetMapping("/tasks/{id}")
    public ResponseEntity<TaskResponse> getTaskById(@PathVariable Long id) {
        return ResponseEntity.ok(taskService.getTaskById(SecurityUtils.getCurrentUserId(), id));
    }

    @PostMapping("/tasks")
    public ResponseEntity<TaskResponse> createTask(@Valid @RequestBody TaskRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(taskService.createTask(SecurityUtils.getCurrentUserId(), request));
    }

    @PutMapping("/tasks/{id}")
    public ResponseEntity<TaskResponse> updateTask(
            @PathVariable Long id,
            @Valid @RequestBody TaskRequest request) {
        return ResponseEntity.ok(taskService.updateTask(SecurityUtils.getCurrentUserId(), id, request));
    }

    @PatchMapping("/tasks/{id}/status")
    public ResponseEntity<TaskResponse> updateTaskStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateTaskStatusRequest request) {
        return ResponseEntity.ok(
                taskService.updateActiveStatus(SecurityUtils.getCurrentUserId(), id, request.isActive()));
    }

    @DeleteMapping("/tasks/{id}")
    public ResponseEntity<Map<String, String>> deleteTask(@PathVariable Long id) {
        taskService.softDeleteTask(SecurityUtils.getCurrentUserId(), id);
        return ResponseEntity.ok(Map.of("message", "Task archived successfully. Historical records preserved."));
    }
}