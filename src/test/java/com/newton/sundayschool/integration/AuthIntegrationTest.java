package com.newton.sundayschool.integration;

import com.newton.sundayschool.dto.request.LoginRequest;
import com.newton.sundayschool.dto.request.RefreshTokenRequest;
import com.newton.sundayschool.dto.response.AuthResponse;
import com.newton.sundayschool.dto.response.ErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @MockitoBean com.africastalking.SmsService atSmsService;
    @MockitoBean com.newton.sundayschool.service.DarajaTokenService darajaTokenService;

    @Autowired
    TestRestTemplate restTemplate;

    private static final String ADMIN_EMAIL = "admin@sundayschool.com";
    private static final String ADMIN_PASSWORD = "Sunday@2024";

    @Test
    void login_withValidCredentials_returns200AndBothTokens() {
        ResponseEntity<AuthResponse> response = restTemplate.postForEntity(
                "/api/auth/login", loginRequest(ADMIN_EMAIL, ADMIN_PASSWORD), AuthResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().getAccessToken()).isNotBlank();
        assertThat(response.getBody().getRefreshToken()).isNotBlank();
        assertThat(response.getBody().getAdmin().getEmail()).isEqualTo(ADMIN_EMAIL);
    }

    @Test
    void login_withBadCredentials_returns401() {
        ResponseEntity<ErrorResponse> response = restTemplate.postForEntity(
                "/api/auth/login", loginRequest(ADMIN_EMAIL, "wrongpassword"), ErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void protectedEndpoint_withValidToken_returns200() {
        AuthResponse auth = restTemplate.postForObject(
                "/api/auth/login", loginRequest(ADMIN_EMAIL, ADMIN_PASSWORD), AuthResponse.class);

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(auth.getAccessToken());

        ResponseEntity<String> response = restTemplate.exchange(
                "/api/children", HttpMethod.GET, new HttpEntity<>(headers), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void loginRefreshLogout_fullTokenRotationCycle() {
        // Login — obtain initial tokens
        AuthResponse loginBody = restTemplate.postForObject(
                "/api/auth/login", loginRequest(ADMIN_EMAIL, ADMIN_PASSWORD), AuthResponse.class);
        String originalRefreshToken = loginBody.getRefreshToken();

        // Refresh — first rotation; original refresh token is now revoked
        RefreshTokenRequest refreshReq = refreshRequest(originalRefreshToken);
        AuthResponse refreshBody = restTemplate.postForObject(
                "/api/auth/refresh", refreshReq, AuthResponse.class);
        assertThat(refreshBody.getAccessToken()).isNotBlank();
        String rotatedRefreshToken = refreshBody.getRefreshToken();
        String newAccessToken = refreshBody.getAccessToken();

        // Attempt to reuse the original (now revoked) refresh token — must fail
        ResponseEntity<ErrorResponse> revokedResponse = restTemplate.postForEntity(
                "/api/auth/refresh", refreshRequest(originalRefreshToken), ErrorResponse.class);
        assertThat(revokedResponse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        // Logout using new access token + rotated refresh token
        HttpHeaders authHeaders = new HttpHeaders();
        authHeaders.setBearerAuth(newAccessToken);
        ResponseEntity<Void> logoutResponse = restTemplate.exchange(
                "/api/auth/logout",
                HttpMethod.POST,
                new HttpEntity<>(refreshRequest(rotatedRefreshToken), authHeaders),
                Void.class);
        assertThat(logoutResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // Rotated refresh token is now revoked after logout — must also fail
        ResponseEntity<ErrorResponse> postLogoutResponse = restTemplate.postForEntity(
                "/api/auth/refresh", refreshRequest(rotatedRefreshToken), ErrorResponse.class);
        assertThat(postLogoutResponse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private LoginRequest loginRequest(String email, String password) {
        LoginRequest req = new LoginRequest();
        req.setEmail(email);
        req.setPassword(password);
        return req;
    }

    private RefreshTokenRequest refreshRequest(String token) {
        RefreshTokenRequest req = new RefreshTokenRequest();
        req.setRefreshToken(token);
        return req;
    }
}
