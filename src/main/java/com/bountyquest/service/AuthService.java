package com.bountyquest.service;

import com.bountyquest.dto.auth.*;
import com.bountyquest.entity.LevelRequirement;
import com.bountyquest.entity.PasswordResetToken;
import com.bountyquest.entity.PlayerProfile;
import com.bountyquest.entity.User;
import com.bountyquest.entity.UserSettings;
import com.bountyquest.exception.BusinessRuleException;
import com.bountyquest.exception.DuplicateResourceException;
import com.bountyquest.repository.*;
import com.bountyquest.security.JwtService;
import com.bountyquest.security.TokenBlacklistService;
import com.bountyquest.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private static final String DEFAULT_TIMEZONE = "Asia/Kolkata";
    private final SecureRandom secureRandom = new SecureRandom();

    private final UserRepository userRepository;
    private final PlayerProfileRepository playerProfileRepository;
    private final UserSettingsRepository userSettingsRepository;
    private final LevelRequirementRepository levelRequirementRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final TokenBlacklistService tokenBlacklistService;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        String trimmedUsername = request.username().trim();

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email already exists.");
        }
        if (userRepository.existsByUsername(trimmedUsername)) {
            throw new DuplicateResourceException("Username is already taken.");
        }

        String resolvedTimezone = resolveTimezone(request.timezone());
        String defaultAvatar = "https://api.dicebear.com/9.x/adventurer/svg?seed=" + trimmedUsername;

        User user = userRepository.save(User.builder()
                .username(trimmedUsername)
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(request.password()))
                .avatarUrl(defaultAvatar)
                .timezone(resolvedTimezone)
                .isActive(true)
                .build());

        PlayerProfile profile = playerProfileRepository.save(PlayerProfile.builder()
                .user(user)
                .currentLevel(1)
                .xpBalance(0L)
                .lifetimeXpEarned(0L)
                .lifetimeXpLost(0L)
                .currentStreak(0)
                .longestStreak(0)
                .build());

        userSettingsRepository.save(UserSettings.builder()
                .user(user)
                .timezone(resolvedTimezone)
                .build());

        UserPrincipal principal = new UserPrincipal(user);
        String jwt = jwtService.generateToken(principal);
        return buildAuthResponse(jwt, user, profile);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.email().trim().toLowerCase(),
                        request.password()
                )
        );

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new BusinessRuleException("User account could not be loaded."));
        PlayerProfile profile = playerProfileRepository.findByUserId(user.getId())
                .orElseThrow(() -> new BusinessRuleException("Player profile missing for account."));

        String jwt = jwtService.generateToken(principal);
        return buildAuthResponse(jwt, user, profile);
    }

    public void logout(String authorizationHeader) {
        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            String token = authorizationHeader.substring(7);
            try {
                Instant expiration = jwtService.extractExpiration(token);
                tokenBlacklistService.revoke(token, expiration);
            } catch (Exception ignored) {
                // Already invalid or expired token requires no further action
            }
        }
    }

    @Transactional
    public void requestPasswordReset(ForgotPasswordRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        userRepository.findByEmail(normalizedEmail).ifPresent(user -> {
            byte[] bytes = new byte[32];
            secureRandom.nextBytes(bytes);
            String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

            passwordResetTokenRepository.save(PasswordResetToken.builder()
                    .user(user)
                    .tokenHash(sha256Hex(rawToken))
                    .expiresAt(Instant.now().plus(30, ChronoUnit.MINUTES))
                    .build());

            // Integrate JavaMailSender / SMTP provider here in production; logged in dev for testing
            log.info("Password reset token generated for {} (dev token: {})", normalizedEmail, rawToken);
        });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String tokenHash = sha256Hex(request.token().trim());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BusinessRuleException("Invalid or expired password reset token."));

        if (resetToken.getUsedAt() != null || resetToken.getExpiresAt().isBefore(Instant.now())) {
            throw new BusinessRuleException("Password reset token has expired or already been used.");
        }

        User user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        resetToken.setUsedAt(Instant.now());

        userRepository.save(user);
        passwordResetTokenRepository.save(resetToken);
    }

    private AuthResponse buildAuthResponse(String jwt, User user, PlayerProfile profile) {
        String rankName = levelRequirementRepository.findByLevel(profile.getCurrentLevel())
                .map(LevelRequirement::getRankName)
                .orElse("Novice");

        return new AuthResponse(
                jwt,
                "Bearer",
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getAvatarUrl(),
                user.getTimezone(),
                profile.getCurrentLevel(),
                rankName,
                profile.getXpBalance()
        );
    }

    private String resolveTimezone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            return DEFAULT_TIMEZONE;
        }
        try {
            return ZoneId.of(timezone.trim()).getId();
        } catch (Exception ex) {
            throw new BusinessRuleException("Invalid timezone identifier: " + timezone);
        }
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}