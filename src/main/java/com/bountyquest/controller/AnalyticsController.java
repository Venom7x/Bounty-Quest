package com.bountyquest.controller;

import com.bountyquest.dto.analytics.HabitAnalyticsResponse;
import com.bountyquest.dto.analytics.ProductivityAnalyticsResponse;
import com.bountyquest.dto.analytics.XpAnalyticsResponse;
import com.bountyquest.security.SecurityUtils;
import com.bountyquest.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/daily")
    public ResponseEntity<ProductivityAnalyticsResponse> getDailyAnalytics(
            @RequestParam(required = false) String range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(
                analyticsService.getDailyAnalytics(SecurityUtils.getCurrentUserId(), range, startDate, endDate));
    }

    @GetMapping("/weekly")
    public ResponseEntity<ProductivityAnalyticsResponse> getWeeklyAnalytics(
            @RequestParam(required = false) String range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(
                analyticsService.getWeeklyAnalytics(SecurityUtils.getCurrentUserId(), range, startDate, endDate));
    }

    @GetMapping("/monthly")
    public ResponseEntity<ProductivityAnalyticsResponse> getMonthlyAnalytics(
            @RequestParam(required = false) String range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(
                analyticsService.getMonthlyAnalytics(SecurityUtils.getCurrentUserId(), range, startDate, endDate));
    }

    @GetMapping("/habits")
    public ResponseEntity<HabitAnalyticsResponse> getHabitAnalytics(
            @RequestParam(required = false) String range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(
                analyticsService.getHabitAnalytics(SecurityUtils.getCurrentUserId(), range, startDate, endDate));
    }

    @GetMapping("/xp")
    public ResponseEntity<XpAnalyticsResponse> getXpAnalytics(
            @RequestParam(required = false) String range,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(
                analyticsService.getXpAnalytics(SecurityUtils.getCurrentUserId(), range, startDate, endDate));
    }
}