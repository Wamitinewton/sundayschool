package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class AuthResponse {
    private String accessToken;
    private String refreshToken;
    private long expiresIn;
    private AdminInfo admin;

    @Data
    @Builder
    public static class AdminInfo {
        private UUID id;
        private String name;
        private String email;
    }
}
