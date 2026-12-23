package com.bountyquest.controller;

import com.bountyquest.dto.habit.*;
import com.bountyquest.security.SecurityUtils;
import com.bountyquest.service.HabitCheckinService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/habits")
@RequiredArgsConstructor
public class HabitCheckinController {

    private final HabitCheckinService habitCheckinService;

    /**
     * Submits a daily check-in (AVOIDED / PERFORMED / EXCUSED) for the specified Negative Habit task ID.
     */
    @PostMapping("/{id}/checkin")
    public ResponseEntity<HabitActionResponse> submitCheckin(
            @PathVariable("id") Long taskId,
            @Valid @RequestBody HabitCheckinRequest request) {
        return ResponseEntity.ok(habitCheckinService.submitCheckin(SecurityUtils.getCurrentUserId(), taskId, request));
    }

    @GetMapping("/checkins")
    public ResponseEntity<List<HabitCheckinResponse>> getCheckins(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(habitCheckinService.getCheckinsForDate(SecurityUtils.getCurrentUserId(), date));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<List<HabitCheckinResponse>> getHabitHistory(@PathVariable("id") Long taskId) {
        return ResponseEntity.ok(habitCheckinService.getHabitHistory(SecurityUtils.getCurrentUserId(), taskId));
    }

    /**
     * Controlled correction for an accidental check-in: posts a REVERSAL + new versioned XP transaction.
     */
    @PutMapping("/checkins/{id}")
    public ResponseEntity<HabitActionResponse> correctCheckin(
            @PathVariable("id") Long checkinId,
            @Valid @RequestBody HabitCorrectionRequest request) {
        return ResponseEntity.ok(habitCheckinService.correctCheckin(SecurityUtils.getCurrentUserId(), checkinId, request));
    }
}