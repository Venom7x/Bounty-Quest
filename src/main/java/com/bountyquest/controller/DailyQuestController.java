package com.bountyquest.controller;

import com.bountyquest.dto.quest.CreateDailyQuestRequest;
import com.bountyquest.dto.quest.QuestActionResponse;
import com.bountyquest.dto.quest.QuestOccurrenceResponse;
import com.bountyquest.security.SecurityUtils;
import com.bountyquest.service.QuestOccurrenceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/quests")
@RequiredArgsConstructor
public class DailyQuestController {

    private final QuestOccurrenceService occurrenceService;

    @GetMapping("/daily")
    public ResponseEntity<List<QuestOccurrenceResponse>> getDailyQuests(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(occurrenceService.getDailyQuests(SecurityUtils.getCurrentUserId(), date));
    }

    @GetMapping("/weekly")
    public ResponseEntity<List<QuestOccurrenceResponse>> getWeeklyQuests(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(occurrenceService.getWeeklyQuests(SecurityUtils.getCurrentUserId(), date));
    }

    @PostMapping("/daily")
    public ResponseEntity<QuestOccurrenceResponse> createDailyQuest(
            @Valid @RequestBody CreateDailyQuestRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(occurrenceService.createAdHocDailyQuest(SecurityUtils.getCurrentUserId(), request));
    }

    @PatchMapping("/{id}/start")
    public ResponseEntity<QuestOccurrenceResponse> startQuest(@PathVariable Long id) {
        return ResponseEntity.ok(occurrenceService.startQuest(SecurityUtils.getCurrentUserId(), id));
    }

    @PatchMapping("/{id}/complete")
    public ResponseEntity<QuestActionResponse> completeQuest(@PathVariable Long id) {
        return ResponseEntity.ok(occurrenceService.completePositiveQuest(SecurityUtils.getCurrentUserId(), id));
    }

    @PatchMapping("/{id}/undo")
    public ResponseEntity<QuestActionResponse> undoCompleteQuest(@PathVariable Long id) {
        return ResponseEntity.ok(occurrenceService.undoCompleteQuest(SecurityUtils.getCurrentUserId(), id));
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<QuestOccurrenceResponse> cancelQuest(@PathVariable Long id) {
        return ResponseEntity.ok(occurrenceService.cancelPositiveQuest(SecurityUtils.getCurrentUserId(), id));
    }

}