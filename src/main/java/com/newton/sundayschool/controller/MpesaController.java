package com.newton.sundayschool.controller;

import com.newton.sundayschool.config.MpesaConfig;
import com.newton.sundayschool.dto.request.MpesaC2bRequest;
import com.newton.sundayschool.dto.request.MpesaStkCallback;
import com.newton.sundayschool.dto.response.MpesaC2bResponse;
import com.newton.sundayschool.service.DarajaTokenService;
import com.newton.sundayschool.service.MpesaCallbackService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Map;

@RestController
@RequestMapping("/api/mpesa")
@RequiredArgsConstructor
@Slf4j
public class MpesaController {

    private final MpesaCallbackService callbackService;
    private final DarajaTokenService darajaTokenService;
    private final MpesaConfig mpesaConfig;
    private final WebClient.Builder webClientBuilder;

    /**
     * Safaricom calls this before completing the transaction.
     * Always accept — edge cases are handled as UNALLOCATED in our system.
     */
    @PostMapping("/c2b/validate")
    public ResponseEntity<MpesaC2bResponse> validateC2b(@RequestBody MpesaC2bRequest req) {
        log.debug("C2B validation for TransID: {}", req.getTransId());
        return ResponseEntity.ok(MpesaC2bResponse.accepted());
    }

    /**
     * Primary ingestion point — Safaricom calls this after the transaction completes.
     * Must respond within 5 seconds; SMS dispatch is async.
     */
    @PostMapping("/c2b/confirm")
    public ResponseEntity<MpesaC2bResponse> confirmC2b(@RequestBody MpesaC2bRequest req) {
        log.info("C2B confirmation: TransID={} amount={} from={}",
                req.getTransId(), req.getTransAmount(), req.getMsisdn());
        try {
            callbackService.handleC2bConfirmation(req);
        } catch (Exception e) {
            log.error("Error processing C2B confirmation for TransID {}", req.getTransId(), e);
        }
        return ResponseEntity.ok(MpesaC2bResponse.success());
    }

    @PostMapping("/stk/callback")
    public ResponseEntity<Void> stkCallback(@RequestBody MpesaStkCallback callback) {
        try {
            callbackService.handleStkCallback(callback);
        } catch (Exception e) {
            log.error("STK callback processing error", e);
        }
        return ResponseEntity.ok().build();
    }

    @PostMapping("/register-urls")
    public ResponseEntity<Map<String, String>> registerUrls() {
        String token = darajaTokenService.getAccessToken();
        Map<String, Object> body = Map.of(
                "ShortCode", mpesaConfig.getShortcode(),
                "ResponseType", "Completed",
                "ConfirmationURL", mpesaConfig.getCallbackBaseUrl() + "/api/mpesa/c2b/confirm",
                "ValidationURL",   mpesaConfig.getCallbackBaseUrl() + "/api/mpesa/c2b/validate"
        );
        try {
            Map<?, ?> response = webClientBuilder.build()
                    .post()
                    .uri(mpesaConfig.getBaseUrl() + "/mpesa/c2b/v1/registerurl")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();
            return ResponseEntity.ok(Map.of("result", String.valueOf(response)));
        } catch (Exception e) {
            log.error("URL registration failed", e);
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "URL registration failed: " + e.getMessage()));
        }
    }
}
