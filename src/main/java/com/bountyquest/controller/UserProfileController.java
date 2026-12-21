package com.bountyquest.controller;

import com.bountyquest.dto.profile.ChangePasswordRequest;
import com.bountyquest.dto.profile.UpdateProfileRequest;
import com.bountyquest.dto.profile.UserProfileResponse;
import com.bountyquest.dto.profile.UserSettingsDto;
import com.bountyquest.security.SecurityUtils;
import com.bountyquest.service.UserProfileService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserProfileController {

    private final UserProfileService userProfileService;

    @GetMapping("/player/profile")
    public ResponseEntity<UserProfileResponse> getProfile() {
        return ResponseEntity.ok(userProfileService.getProfile(SecurityUtils.getCurrentUserId()));
    }

    @PutMapping("/player/profile")
    public ResponseEntity<UserProfileResponse> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        return ResponseEntity.ok(userProfileService.updateProfile(SecurityUtils.getCurrentUserId(), request));
    }

    @PatchMapping("/player/password")
    public ResponseEntity<Map<String, String>> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        userProfileService.changePassword(SecurityUtils.getCurrentUserId(), request);
        return ResponseEntity.ok(Map.of("message", "Password updated successfully."));
    }

    @GetMapping("/settings")
    public ResponseEntity<UserSettingsDto> getSettings() {
        return ResponseEntity.ok(userProfileService.getSettings(SecurityUtils.getCurrentUserId()));
    }

    @PutMapping("/settings")
    public ResponseEntity<UserSettingsDto> updateSettings(@Valid @RequestBody UserSettingsDto request) {
        return ResponseEntity.ok(userProfileService.updateSettings(SecurityUtils.getCurrentUserId(), request));
    }
}