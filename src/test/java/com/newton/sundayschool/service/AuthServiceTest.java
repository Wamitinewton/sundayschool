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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private AdminRepository adminRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private JwtTokenProvider tokenProvider;
    @Mock private JwtConfig jwtConfig;
    @Mock private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AuthService authService;

    private Admin admin;

    @BeforeEach
    void setUp() {
        admin = Admin.builder()
                .id(UUID.randomUUID())
                .email("admin@test.com")
                .passwordHash("$2a$12$hashed")
                .name("Admin")
                .build();
    }

    @Test
    void login_withValidCredentials_returnsAccessAndRefreshTokens() {
        LoginRequest request = loginRequest("admin@test.com", "secret");

        when(adminRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("secret", "$2a$12$hashed")).thenReturn(true);
        when(tokenProvider.generateAccessToken(admin)).thenReturn("access.token.value");
        when(jwtConfig.getAccessTokenExpiryMs()).thenReturn(900000L);
        when(jwtConfig.getRefreshTokenExpiryDays()).thenReturn(7);
        when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AuthResponse response = authService.login(request);

        assertThat(response.getAccessToken()).isEqualTo("access.token.value");
        assertThat(response.getRefreshToken()).isNotBlank();
        assertThat(response.getAdmin().getEmail()).isEqualTo("admin@test.com");
        assertThat(response.getExpiresIn()).isEqualTo(900L);
    }

    @Test
    void login_withWrongPassword_throwsBadCredentials() {
        LoginRequest request = loginRequest("admin@test.com", "wrong");

        when(adminRepository.findByEmail("admin@test.com")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("wrong", "$2a$12$hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void login_withUnknownEmail_throwsBadCredentials() {
        LoginRequest request = loginRequest("nobody@test.com", "secret");

        when(adminRepository.findByEmail("nobody@test.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void refresh_withValidToken_returnsNewTokensAndRevokesOld() {
        RefreshToken stored = storedToken(false, OffsetDateTime.now().plusDays(1));
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.of(stored));
        when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(tokenProvider.generateAccessToken(admin)).thenReturn("new.access.token");
        when(jwtConfig.getAccessTokenExpiryMs()).thenReturn(900000L);
        when(jwtConfig.getRefreshTokenExpiryDays()).thenReturn(7);

        AuthResponse response = authService.refresh(refreshRequest());

        assertThat(response.getAccessToken()).isEqualTo("new.access.token");
        assertThat(response.getRefreshToken()).isNotBlank();
        assertThat(stored.isRevoked()).isTrue();
    }

    @Test
    void refresh_withRevokedToken_throwsBadCredentials() {
        RefreshToken stored = storedToken(true, OffsetDateTime.now().plusDays(1));
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> authService.refresh(refreshRequest()))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("expired or revoked");
    }

    @Test
    void refresh_withExpiredToken_throwsBadCredentials() {
        RefreshToken stored = storedToken(false, OffsetDateTime.now().minusDays(1));
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> authService.refresh(refreshRequest()))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("expired or revoked");
    }

    @Test
    void refresh_withUnknownTokenHash_throwsBadCredentials() {
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.refresh(refreshRequest()))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void logout_withValidToken_setsRevokedTrue() {
        RefreshToken stored = storedToken(false, OffsetDateTime.now().plusDays(1));
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.of(stored));
        when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        authService.logout(refreshRequest());

        assertThat(stored.isRevoked()).isTrue();
        verify(refreshTokenRepository).save(stored);
    }

    @Test
    void logout_withUnknownToken_doesNotThrow() {
        when(refreshTokenRepository.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatNoException().isThrownBy(() -> authService.logout(refreshRequest()));
    }

    @Test
    void cleanExpiredTokens_delegatesToRepository() {
        when(refreshTokenRepository.deleteExpiredTokens(any())).thenReturn(3);

        authService.cleanExpiredTokens();

        verify(refreshTokenRepository).deleteExpiredTokens(any(OffsetDateTime.class));
    }

    private LoginRequest loginRequest(String email, String password) {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        return req;
    }

    private RefreshTokenRequest refreshRequest() {
        RefreshTokenRequest req = new RefreshTokenRequest();
        req.setRefreshToken(UUID.randomUUID().toString());
        return req;
    }

    private RefreshToken storedToken(boolean revoked, OffsetDateTime expiresAt) {
        return RefreshToken.builder()
                .id(UUID.randomUUID())
                .admin(admin)
                .tokenHash("irrelevant-hash")
                .revoked(revoked)
                .expiresAt(expiresAt)
                .build();
    }
}
