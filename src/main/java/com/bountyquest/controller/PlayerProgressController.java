package com.bountyquest.controller;

import com.bountyquest.dto.dashboard.DashboardResponse;
import com.bountyquest.dto.player.DailyCalendarCell;
import com.bountyquest.dto.player.StreakSummaryResponse;
import com.bountyquest.dto.player.XpTransactionResponse;
import com.bountyquest.dto.xp.LevelProgressResponse;
import com.bountyquest.entity.PlayerProfile;
import com.bountyquest.exception.ResourceNotFoundException;
import com.bountyquest.repository.PlayerProfileRepository;
import com.bountyquest.security.SecurityUtils;
import com.bountyquest.service.DashboardService;
import com.bountyquest.service.LevelingService;
import com.bountyquest.service.StreakService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PlayerProgressController {

    private final DashboardService dashboardService;
    private final PlayerProfileRepository playerProfileRepository;
    private final LevelingService levelingService;
    private final StreakService streakService;

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardResponse> getDashboard() {
        return ResponseEntity.ok(dashboardService.getDashboard(SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/player/xp-history")
    public ResponseEntity<Page<XpTransactionResponse>> getXpHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return ResponseEntity.ok(
                dashboardService.getXpHistory(SecurityUtils.getCurrentUserId(), PageRequest.of(Math.max(page, 0), safeSize))
        );
    }

    @GetMapping("/player/level")
    public ResponseEntity<LevelProgressResponse> getPlayerLevel() {
        Long userId = SecurityUtils.getCurrentUserId();
        PlayerProfile profile = playerProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Player profile not found."));
        return ResponseEntity.ok(levelingService.toProgressResponse(profile));
    }

    @GetMapping("/player/streaks")
    public ResponseEntity<StreakSummaryResponse> getPlayerStreaks() {
        return ResponseEntity.ok(streakService.getStreakSummary(SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/calendar")
    public ResponseEntity<List<DailyCalendarCell>> getMonthlyCalendar(
            @RequestParam(required = false) String month) {
        YearMonth yearMonth = (month != null && !month.isBlank()) ? YearMonth.parse(month) : YearMonth.now();
        return ResponseEntity.ok(dashboardService.getMonthlyCalendar(SecurityUtils.getCurrentUserId(), yearMonth));
    }
}