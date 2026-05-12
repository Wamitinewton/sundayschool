# WF-05 — Authentication & Spring Security

## Goal
Implement the complete JWT authentication system: Spring Security filter chain, JWT token
provider, login/refresh/logout endpoints, and the admin UserDetails integration. After this
workflow all protected endpoints will require a valid `Authorization: Bearer` header.

## Prerequisites
- WF-01 (spring-boot-starter-security, jjwt deps in pom.xml)
- WF-03 (`Admin`, `RefreshToken` entities exist)
- WF-04 (`AdminRepository`, `RefreshTokenRepository` exist)

---

## Files to Create

### Package layout
```
config/         SecurityConfig.java, JwtConfig.java
security/       JwtTokenProvider.java, JwtAuthFilter.java, AdminUserDetailsService.java
service/        AuthService.java
controller/     AuthController.java
dto/request/    LoginRequest.java, RefreshTokenRequest.java
dto/response/   AuthResponse.java
```

---

## Step 1 — `JwtConfig.java`

Bind JWT properties from `application.yml`.

```java
package com.newton.sundayschool.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "jwt")
@Getter @Setter
public class JwtConfig {
    private String secret;
    private long accessTokenExpiryMs;
    private int refreshTokenExpiryDays;
}
```

---

## Step 2 — `JwtTokenProvider.java`

Signs, validates, and extracts claims from JWT access tokens using JJWT 0.12.x.

Key behaviours:
- `generateAccessToken(Admin admin)` → signed JWT with claims: `sub` (admin UUID), `email`, `role: ADMIN`
- `validateToken(String token)` → returns `true` if signature and expiry are valid
- `getSubject(String token)` → extracts `sub` (admin UUID as String)
- Uses `Jwts.parser().verifyWith(secretKey)` (JJWT 0.12 API — **not** the deprecated `.setSigningKey()`)
- The secret key is derived from `JwtConfig.secret` via `Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret))`

```java
package com.newton.sundayschool.security;

import com.newton.sundayschool.config.JwtConfig;
import com.newton.sundayschool.model.Admin;
import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import javax.crypto.SecretKey;
import java.util.Date;

@Component
@RequiredArgsConstructor
public class JwtTokenProvider {

    private final JwtConfig jwtConfig;

    private SecretKey secretKey() {
        return Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtConfig.getSecret()));
    }

    public String generateAccessToken(Admin admin) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + jwtConfig.getAccessTokenExpiryMs());
        return Jwts.builder()
                .subject(admin.getId().toString())
                .claim("email", admin.getEmail())
                .claim("role", "ADMIN")
                .issuedAt(now)
                .expiration(expiry)
                .signWith(secretKey())
                .compact();
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parser().verifyWith(secretKey()).build().parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    public String getSubject(String token) {
        return Jwts.parser()
                .verifyWith(secretKey())
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
    }
}
```

---

## Step 3 — `AdminUserDetailsService.java`

Loads the admin by UUID (used by `JwtAuthFilter` after token validation).

```java
package com.newton.sundayschool.security;

import com.newton.sundayschool.repository.AdminRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminUserDetailsService implements UserDetailsService {

    private final AdminRepository adminRepository;

    @Override
    public UserDetails loadUserByUsername(String adminId) throws UsernameNotFoundException {
        var admin = adminRepository.findById(UUID.fromString(adminId))
                .orElseThrow(() -> new UsernameNotFoundException("Admin not found: " + adminId));
        return new User(
                admin.getId().toString(),
                admin.getPasswordHash(),
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );
    }
}
```

---

## Step 4 — `JwtAuthFilter.java`

`OncePerRequestFilter` that extracts the Bearer token, validates it, and populates
`SecurityContextHolder`.

```java
package com.newton.sundayschool.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtTokenProvider tokenProvider;
    private final AdminUserDetailsService userDetailsService;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);
        if (tokenProvider.validateToken(token)) {
            String adminId = tokenProvider.getSubject(token);
            UserDetails userDetails = userDetailsService.loadUserByUsername(adminId);
            var auth = new UsernamePasswordAuthenticationToken(
                    userDetails, null, userDetails.getAuthorities());
            auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(auth);
        }

        filterChain.doFilter(request, response);
    }
}
```

---

## Step 5 — `SecurityConfig.java`

Spring Security filter chain. Defines which endpoints are public, configures CORS, disables
CSRF (stateless REST API), and wires the JWT filter.

```java
package com.newton.sundayschool.config;

import com.newton.sundayschool.security.JwtAuthFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;
import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;

    @Value("${app.frontend-origin:http://localhost:3000}")
    private String frontendOrigin;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/api/auth/login",
                    "/api/auth/refresh",
                    "/api/mpesa/**"
                ).permitAll()
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        var config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(frontendOrigin));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
```

Also add to `application.yml`:
```yaml
app:
  frontend-origin: ${FRONTEND_ORIGIN:http://localhost:3000}
```

---

## Step 6 — DTOs

### `LoginRequest.java`
```java
package com.newton.sundayschool.dto.request;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class LoginRequest {
    @NotBlank @Email
    private String email;
    @NotBlank
    private String password;
}
```

### `RefreshTokenRequest.java`
```java
package com.newton.sundayschool.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class RefreshTokenRequest {
    @NotBlank
    private String refreshToken;
}
```

### `AuthResponse.java`
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.util.UUID;

@Data @Builder
public class AuthResponse {
    private String accessToken;
    private String refreshToken;
    private long expiresIn;
    private AdminInfo admin;

    @Data @Builder
    public static class AdminInfo {
        private UUID id;
        private String name;
        private String email;
    }
}
```

---

## Step 7 — `AuthService.java`

Handles login, token issuance, refresh, and logout. Refresh tokens are stored as SHA-256 hashes.
Raw refresh tokens are random UUIDs.

Key behaviours:
- `login(LoginRequest)` → verify password with `PasswordEncoder`, issue both tokens
- `refresh(String rawToken)` → SHA-256 hash the raw token, look up in DB, check not revoked or
  expired, issue new access token, rotate refresh token (revoke old, create new)
- `logout(String rawToken)` → set `revoked = true` on the matching `RefreshToken` row
- `generateRefreshToken(Admin admin)` → create raw UUID, hash it, save to DB, return raw UUID
- A `@Scheduled(cron = "0 0 3 * * *")` method deletes expired refresh token rows daily at 3am.

```java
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
import org.springframework.security.authentication.*;
import org.springframework.security.core.Authentication;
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
```

---

## Step 8 — `AuthController.java`

```java
package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.request.LoginRequest;
import com.newton.sundayschool.dto.request.RefreshTokenRequest;
import com.newton.sundayschool.dto.response.AuthResponse;
import com.newton.sundayschool.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request);
        return ResponseEntity.noContent().build();
    }
}
```

---

## Acceptance Criteria

- `POST /api/auth/login` with valid credentials returns `200` with `accessToken` and `refreshToken`.
- `POST /api/auth/login` with wrong password returns `401`.
- `POST /api/auth/refresh` with a valid refresh token returns new tokens.
- `POST /api/auth/refresh` with an expired or revoked token returns `401`.
- `POST /api/auth/logout` revokes the token and returns `204`.
- `GET /api/children` without a Bearer token returns `403`.
- `GET /api/children` with a valid Bearer token passes the security filter
  (endpoint doesn't exist yet — it will return 404, which confirms security is working).
- `POST /api/mpesa/c2b/confirm` without a Bearer token is **permitted** (returns 404 until WF-08).
