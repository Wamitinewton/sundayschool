package com.newton.sundayschool.service;

import com.newton.sundayschool.config.JwtConfig;
import com.newton.sundayschool.dto.request.LoginRequest;
import com.newton.sundayschool.dto.request.RefreshTokenRequest;
import com.newton.sundayschool.dto.response.AuthResponse;
import com.newton.sundayschool.model.Admin;
import com.newton.sundayschool.model.RefreshToken;
import com.newton.sundayschool.repository.AdminRepository;
import com.newton.sundayschool.repository.RefreshTokenRepository;
import com.newton.sundayschool.security.JwtTokenProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final AdminRepository adminRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtTokenProvider tokenProvider;
    private final JwtConfig jwtConfig;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public AuthResponse login(LoginRequest request) {
        Admin admin = adminRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));
        if (!passwordEncoder.matches(request.getPassword(), admin.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }
        String accessToken = tokenProvider.generateAccessToken(admin);
        String rawRefreshToken = generateRefreshToken(admin);
        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(rawRefreshToken)
                .expiresIn(jwtConfig.getAccessTokenExpiryMs() / 1000)
                .admin(AuthResponse.AdminInfo.builder()
                        .id(admin.getId())
                        .name(admin.getName())
                        .email(admin.getEmail())
                        .build())
                .build();
    }

    @Transactional
    public AuthResponse refresh(RefreshTokenRequest request) {
        String hash = sha256(request.getRefreshToken());
        RefreshToken stored = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));
        if (stored.isRevoked() || stored.getExpiresAt().isBefore(OffsetDateTime.now())) {
            throw new BadCredentialsException("Refresh token expired or revoked");
        }
        stored.setRevoked(true);
        refreshTokenRepository.save(stored);
        Admin admin = stored.getAdmin();
        String newAccessToken = tokenProvider.generateAccessToken(admin);
        String newRawRefreshToken = generateRefreshToken(admin);
        return AuthResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(newRawRefreshToken)
                .expiresIn(jwtConfig.getAccessTokenExpiryMs() / 1000)
                .build();
    }

    @Transactional
    public void logout(RefreshTokenRequest request) {
        String hash = sha256(request.getRefreshToken());
        refreshTokenRepository.findByTokenHash(hash).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
        });
    }

    private String generateRefreshToken(Admin admin) {
        String raw = UUID.randomUUID().toString();
        String hash = sha256(raw);
        RefreshToken token = RefreshToken.builder()
                .admin(admin)
                .tokenHash(hash)
                .expiresAt(OffsetDateTime.now().plusDays(jwtConfig.getRefreshTokenExpiryDays()))
                .revoked(false)
                .build();
        refreshTokenRepository.save(token);
        return raw;
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void cleanExpiredTokens() {
        int deleted = refreshTokenRepository.deleteExpiredTokens(OffsetDateTime.now());
        log.info("Cleaned {} expired refresh tokens", deleted);
    }
}
