package com.newton.sundayschool.service;

import com.newton.sundayschool.config.MpesaConfig;
import com.newton.sundayschool.exception.MpesaException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

@Service
@RequiredArgsConstructor
@Slf4j
public class DarajaTokenService {

    private final MpesaConfig mpesaConfig;
    private final WebClient.Builder webClientBuilder;

    private record CachedToken(String value, Instant expiresAt) {}
    private final AtomicReference<CachedToken> tokenCache = new AtomicReference<>();

    public String getAccessToken() {
        CachedToken cached = tokenCache.get();
        if (cached != null && Instant.now().isBefore(cached.expiresAt())) {
            return cached.value();
        }
        return refreshToken();
    }

    @Scheduled(fixedDelay = 3_300_000)
    public String refreshToken() {
        String credentials = Base64.getEncoder().encodeToString(
                (mpesaConfig.getConsumerKey() + ":" + mpesaConfig.getConsumerSecret())
                        .getBytes(StandardCharsets.UTF_8));
        try {
            Map<?, ?> response = webClientBuilder.build()
                    .get()
                    .uri(mpesaConfig.getBaseUrl() + "/oauth/v1/generate?grant_type=client_credentials")
                    .header("Authorization", "Basic " + credentials)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            String token = (String) response.get("access_token");
            int expiresIn = Integer.parseInt(response.get("expires_in").toString());
            tokenCache.set(new CachedToken(token, Instant.now().plusSeconds(expiresIn - 60)));
            log.info("Daraja access token refreshed, expires in {}s", expiresIn);
            return token;
        } catch (Exception e) {
            log.error("Failed to fetch Daraja OAuth token", e);
            throw new MpesaException("Could not obtain Daraja OAuth token: " + e.getMessage());
        }
    }
}
