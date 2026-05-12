# WF-10 — STK Push (Admin-Initiated Payment Request)

## Goal
Implement admin-initiated M-Pesa STK Push: the admin triggers a payment prompt to a parent's
phone via the Daraja API, and Safaricom calls back when the parent responds. Also implement
Daraja OAuth token caching and the C2B URL registration endpoint.

## Prerequisites
- WF-08 (`MpesaController`, `MpesaCallbackService`, `MpesaConfig`, `WebClientConfig`)
- WF-07 (`AllocationService.processAllocation`)
- WF-04 (`PaymentRepository.findByCheckoutRequestId`)

---

## Step 1 — Daraja OAuth Token Cache

`MpesaConfig` needs a method to fetch and cache the OAuth Bearer token. Safaricom tokens
expire in ~3600 seconds; refresh 60 seconds early.

Add a cached token field and a `@Scheduled` refresher. Implement in a new bean or directly
inside `MpesaConfig` — prefer a dedicated `DarajaTokenService`:

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.config.MpesaConfig;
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

    @Scheduled(fixedDelay = 3300_000) // refresh every 55 minutes
    public String refreshToken() {
        String credentials = Base64.getEncoder().encodeToString(
                (mpesaConfig.getConsumerKey() + ":" + mpesaConfig.getConsumerSecret())
                        .getBytes(StandardCharsets.UTF_8));
        try {
            Map<?, ?> response = webClientBuilder.build()
                    .get()
                    .uri(mpesaConfig.getBaseUrl() +
                            "/oauth/v1/generate?grant_type=client_credentials")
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
            throw new com.newton.sundayschool.exception.MpesaException(
                    "Could not obtain Daraja OAuth token: " + e.getMessage());
        }
    }
}
```

---

## Step 2 — STK Push Request/Response DTOs

### `StkPushRequest.java` (admin → backend)
```java
package com.newton.sundayschool.dto.request;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
import java.util.UUID;

@Data
public class StkPushRequest {
    @NotNull
    private UUID parentId;
    @NotNull @Positive @Max(1_000_000)
    private BigDecimal amount;
    @NotBlank @Size(max = 12)
    private String accountReference;
    @NotBlank @Size(max = 13)
    private String description;
}
```

### `StkPushInitiateResponse.java` (backend → admin)
```java
package com.newton.sundayschool.dto.response;

import lombok.*;

@Data @Builder
public class StkPushInitiateResponse {
    private String checkoutRequestId;
    private String message;
}
```

### `MpesaStkCallback.java` (Safaricom → backend)

Map Safaricom's nested callback structure:

```java
package com.newton.sundayschool.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import java.util.List;

@Data
public class MpesaStkCallback {

    @JsonProperty("Body")
    private Body body;

    @Data
    public static class Body {
        @JsonProperty("stkCallback")
        private StkCallback stkCallback;
    }

    @Data
    public static class StkCallback {
        @JsonProperty("MerchantRequestID")
        private String merchantRequestId;
        @JsonProperty("CheckoutRequestID")
        private String checkoutRequestId;
        @JsonProperty("ResultCode")
        private int resultCode;
        @JsonProperty("ResultDesc")
        private String resultDesc;
        @JsonProperty("CallbackMetadata")
        private CallbackMetadata callbackMetadata;
    }

    @Data
    public static class CallbackMetadata {
        @JsonProperty("Item")
        private List<MetadataItem> items;
    }

    @Data
    public static class MetadataItem {
        @JsonProperty("Name")
        private String name;
        @JsonProperty("Value")
        private Object value;
    }

    // Convenience: extract a metadata value by name
    public Object getMetadataValue(String name) {
        if (body == null || body.getStkCallback() == null
                || body.getStkCallback().getCallbackMetadata() == null) return null;
        return body.getStkCallback().getCallbackMetadata().getItems().stream()
                .filter(i -> name.equals(i.getName()))
                .map(MetadataItem::getValue)
                .findFirst().orElse(null);
    }
}
```

---

## Step 3 — `StkPushService.java`

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.config.MpesaConfig;
import com.newton.sundayschool.dto.request.StkPushRequest;
import com.newton.sundayschool.dto.response.StkPushInitiateResponse;
import com.newton.sundayschool.exception.MpesaException;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.repository.ParentRepository;
import com.newton.sundayschool.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class StkPushService {

    private final MpesaConfig mpesaConfig;
    private final DarajaTokenService darajaTokenService;
    private final ParentRepository parentRepository;
    private final PaymentRepository paymentRepository;
    private final WebClient.Builder webClientBuilder;

    @Transactional
    public StkPushInitiateResponse initiate(StkPushRequest req) {
        var parent = parentRepository.findById(req.getParentId())
                .orElseThrow(() -> new ResourceNotFoundException("Parent not found"));

        String timestamp = OffsetDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String password = Base64.getEncoder().encodeToString(
                (mpesaConfig.getShortcode() + mpesaConfig.getPasskey() + timestamp)
                        .getBytes());

        Map<String, Object> body = Map.of(
                "BusinessShortCode", mpesaConfig.getShortcode(),
                "Password", password,
                "Timestamp", timestamp,
                "TransactionType", "CustomerPayBillOnline",
                "Amount", req.getAmount().intValue(),
                "PartyA", parent.getPhoneNumber(),
                "PartyB", mpesaConfig.getShortcode(),
                "PhoneNumber", parent.getPhoneNumber(),
                "CallBackURL", mpesaConfig.getCallbackBaseUrl() + "/api/mpesa/stk/callback",
                "AccountReference", req.getAccountReference(),
                "TransactionDesc", req.getDescription()
        );

        try {
            Map<?, ?> response = webClientBuilder.build()
                    .post()
                    .uri(mpesaConfig.getBaseUrl() + "/mpesa/stkpush/v1/processrequest")
                    .header("Authorization", "Bearer " + darajaTokenService.getAccessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            String checkoutId = (String) response.get("CheckoutRequestID");
            String responseCode = (String) response.get("ResponseCode");

            if (!"0".equals(responseCode)) {
                throw new MpesaException("STK push rejected by Daraja: " + response.get("ResponseDescription"));
            }

            // Save a pending payment record for correlation
            Payment pending = Payment.builder()
                    .phoneNumber(parent.getPhoneNumber())
                    .amount(req.getAmount())
                    .mpesaRef("STK_PENDING_" + checkoutId)
                    .accountReference(req.getAccountReference())
                    .source(Payment.Source.STK_PUSH)
                    .status(Payment.Status.PROCESSING)
                    .parent(parent)
                    .checkoutRequestId(checkoutId)
                    .build();
            paymentRepository.save(pending);

            log.info("STK push initiated for parent {}: checkoutId={}", parent.getId(), checkoutId);
            return StkPushInitiateResponse.builder()
                    .checkoutRequestId(checkoutId)
                    .message("STK push sent. Awaiting parent confirmation.")
                    .build();

        } catch (MpesaException e) {
            throw e;
        } catch (Exception e) {
            log.error("STK push initiation failed", e);
            throw new MpesaException("STK push failed: " + e.getMessage());
        }
    }
}
```

---

## Step 4 — `MpesaCallbackService` — Add STK Callback Handler

Add `handleStkCallback(MpesaStkCallback)` to the existing `MpesaCallbackService`:

```java
public void handleStkCallback(MpesaStkCallback callback) {
    var stk = callback.getBody().getStkCallback();
    String checkoutId = stk.getCheckoutRequestId();

    if (stk.getResultCode() != 0) {
        // Payment cancelled / failed — mark CANCELLED
        paymentRepository.findByCheckoutRequestId(checkoutId).ifPresent(p -> {
            p.setStatus(Payment.Status.CANCELLED);
            paymentRepository.save(p);
            log.info("STK push cancelled for checkoutId={}: {}", checkoutId, stk.getResultDesc());
        });
        return;
    }

    // Extract metadata
    String receiptNumber  = String.valueOf(callback.getMetadataValue("MpesaReceiptNumber"));
    Object amountVal      = callback.getMetadataValue("Amount");
    Object phoneVal       = callback.getMetadataValue("PhoneNumber");

    if (receiptNumber == null || "null".equals(receiptNumber)) {
        log.error("STK callback missing MpesaReceiptNumber for checkoutId={}", checkoutId);
        return;
    }

    // Idempotency
    if (paymentRepository.existsByMpesaRef(receiptNumber)) {
        log.info("Duplicate STK callback for receipt {}. Ignored.", receiptNumber);
        return;
    }

    String phone = phoneNormalizer.normalise(String.valueOf(phoneVal));
    java.math.BigDecimal amount = new java.math.BigDecimal(String.valueOf(amountVal));

    // Update the pending placeholder record
    paymentRepository.findByCheckoutRequestId(checkoutId).ifPresent(pending -> {
        pending.setMpesaRef(receiptNumber);
        pending.setPhoneNumber(phone);
        pending.setAmount(amount);
        pending.setStatus(Payment.Status.PROCESSING);
        paymentRepository.save(pending);

        AllocationOutcome outcome = allocationService.processAllocation(pending);
        smsService.sendAllocationSms(phone, amount, outcome);
    });
}
```

---

## Step 5 — Add STK Callback Endpoint to `MpesaController`

```java
@PostMapping("/stk/callback")
public ResponseEntity<Void> stkCallback(@RequestBody MpesaStkCallback callback) {
    try {
        callbackService.handleStkCallback(callback);
    } catch (Exception e) {
        log.error("STK callback processing error", e);
    }
    return ResponseEntity.ok().build();
}
```

---

## Step 6 — Add STK Push Endpoint to `PaymentController`

```java
// Add this import and field
private final StkPushService stkPushService;

@PostMapping("/stk-push")
public ResponseEntity<StkPushInitiateResponse> stkPush(
        @Valid @RequestBody StkPushRequest req) {
    return ResponseEntity.accepted().body(stkPushService.initiate(req));
}
```

---

## Step 7 — C2B URL Registration Endpoint

Add this protected endpoint to `MpesaController` for one-time setup:

```java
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
        return ResponseEntity.internalServerError()
                .body(Map.of("error", "URL registration failed: " + e.getMessage()));
    }
}
```

> Add `darajaTokenService` and `webClientBuilder` as constructor-injected fields on the
> controller, or move this to a dedicated `MpesaAdminService`.

---

## Acceptance Criteria

- `POST /api/payments/stk-push` with a valid parentId calls Daraja sandbox and returns `202`
  with a `checkoutRequestId`.
- A pending `payments` row is saved with `status = PROCESSING` and `checkoutRequestId` set.
- When Safaricom calls `POST /api/mpesa/stk/callback` with `ResultCode: 0`, the payment is
  updated and `AllocationService.processAllocation()` runs.
- When `ResultCode != 0` (user cancelled), the payment row is set to `CANCELLED`.
- Sending the same `MpesaReceiptNumber` twice does not create duplicate allocations.
- Daraja OAuth token is cached and reused across multiple calls.
- `POST /api/mpesa/register-urls` (with JWT) triggers the Daraja URL registration call.
