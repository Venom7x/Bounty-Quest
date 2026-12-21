package com.bountyquest.service;

import com.bountyquest.dto.profile.ChangePasswordRequest;
import com.bountyquest.dto.profile.UpdateProfileRequest;
import com.bountyquest.dto.profile.UserProfileResponse;
import com.bountyquest.dto.profile.UserSettingsDto;
import com.bountyquest.entity.LevelRequirement;
import com.bountyquest.entity.PlayerProfile;
import com.bountyquest.entity.User;
import com.bountyquest.entity.UserSettings;
import com.bountyquest.exception.BusinessRuleException;
import com.bountyquest.exception.DuplicateResourceException;
import com.bountyquest.exception.ResourceNotFoundException;
import com.bountyquest.repository.LevelRequirementRepository;
import com.bountyquest.repository.PlayerProfileRepository;
import com.bountyquest.repository.UserRepository;
import com.bountyquest.repository.UserSettingsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;

@Service
@RequiredArgsConstructor
public class UserProfileService {

    private final UserRepository userRepository;
    private final PlayerProfileRepository playerProfileRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final LevelRequirementRepository levelRequirementRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        PlayerProfile profile = playerProfileRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Player profile not found."));
        LevelRequirement levelReq = levelRequirementRepository.findByLevel(profile.getCurrentLevel())
                .orElseThrow(() -> new BusinessRuleException("Level configuration missing for level " + profile.getCurrentLevel()));

        long xpIntoLevel = Math.max(0L, profile.getXpBalance() - levelReq.getCumulativeXpStart());
        double progressPct = Math.min(100.0,
                Math.round((xpIntoLevel * 10000.0) / levelReq.getRequiredXp()) / 100.0);

        return new UserProfileResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getAvatarUrl(),
                user.getTimezone(),
                profile.getCurrentLevel(),
                levelReq.getRankName(),
                profile.getXpBalance(),
                xpIntoLevel,
                levelReq.getRequiredXp(),
                progressPct,
                profile.getLifetimeXpEarned(),
                profile.getLifetimeXpLost(),
                profile.getCurrentStreak(),
                profile.getLongestStreak(),
                user.getCreatedAt()
        );
    }

    @Transactional
    public UserProfileResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (request.username() != null && !request.username().isBlank()) {
            String trimmed = request.username().trim();
            if (!trimmed.equals(user.getUsername()) && userRepository.existsByUsername(trimmed)) {
                throw new DuplicateResourceException("Username is already taken.");
            }
            user.setUsername(trimmed);
        }

        if (request.avatarUrl() != null) {
            user.setAvatarUrl(request.avatarUrl().trim());
        }

        if (request.timezone() != null && !request.timezone().isBlank()) {
            String validTz = validateTimezone(request.timezone());
            user.setTimezone(validTz);
            userSettingsRepository.findByUserId(userId).ifPresent(settings -> {
                settings.setTimezone(validTz);
                userSettingsRepository.save(settings);
            });
        }

        userRepository.save(user);
        return getProfile(userId);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BusinessRuleException("Current password is incorrect.");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
    }

    @Transactional(readOnly = true)
    public UserSettingsDto getSettings(Long userId) {
        UserSettings settings = userSettingsRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User settings not found."));
        return toSettingsDto(settings);
    }

    @Transactional
    public UserSettingsDto updateSettings(Long userId, UserSettingsDto dto) {
        UserSettings settings = userSettingsRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User settings not found."));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        String validTz = validateTimezone(dto.timezone());
        settings.setTheme(dto.theme().trim());
        settings.setTimezone(validTz);
        settings.setDailyGoal(dto.dailyGoal());
        settings.setMissingCheckinPolicy(dto.missingCheckinPolicy());
        settings.setStrictNegativeStreak(dto.strictNegativeStreak());
        settings.setCycleResetTime(dto.cycleResetTime());
        settings.setNotificationEnabled(dto.notificationEnabled());
        settings.setSoundEnabled(dto.soundEnabled());

        user.setTimezone(validTz);
        userRepository.save(user);
        return toSettingsDto(userSettingsRepository.save(settings));
    }

    private UserSettingsDto toSettingsDto(UserSettings s) {
        return new UserSettingsDto(
                s.getTheme(),
                s.getTimezone(),
                s.getDailyGoal(),
                s.getMissingCheckinPolicy(),
                s.getStrictNegativeStreak(),
                s.getCycleResetTime(),
                s.getNotificationEnabled(),
                s.getSoundEnabled()
        );
    }

    private String validateTimezone(String tz) {
        try {
            return ZoneId.of(tz.trim()).getId();
        } catch (Exception ex) {
            throw new BusinessRuleException("Invalid timezone identifier: " + tz);
        }
    }
}