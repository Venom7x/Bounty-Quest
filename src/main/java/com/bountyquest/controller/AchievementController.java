package com.bountyquest.controller;

import com.bountyquest.dto.achievement.AchievementResponse;
import com.bountyquest.security.SecurityUtils;
import com.bountyquest.service.AchievementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/achievements")
@RequiredArgsConstructor
public class AchievementController {

    private final AchievementService achievementService;

    @GetMapping
    public ResponseEntity<List<AchievementResponse>> getAllAchievements() {
        return ResponseEntity.ok(achievementService.getAllAchievementsForUser(SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/unlocked")
    public ResponseEntity<List<AchievementResponse>> getUnlockedAchievements() {
        return ResponseEntity.ok(achievementService.getUnlockedAchievements(SecurityUtils.getCurrentUserId()));
    }
}