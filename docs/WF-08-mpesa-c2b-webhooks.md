# WF-08 — M-Pesa C2B Webhooks

## Goal
Implement the M-Pesa C2B validation and confirmation webhook endpoints. These are the primary
payment ingestion points — they receive POST requests from Safaricom Daraja and must respond
within 5 seconds.

## Prerequisites
- WF-07 (`AllocationService.processAllocation()` complete)
- WF-05 (Security config permits `POST /api/mpesa/**` without JWT)

---

## Step 1 — `MpesaConfig.java`

Bind M-Pesa properties from `application.yml`.

```java
package com.newton.sundayschool.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "mpesa")
@Getter @Setter
public class MpesaConfig {
    private String consumerKey;
    private String consumerSecret;
    private String shortcode;
    private String passkey;
    private String environment;
    private String callbackBaseUrl;

    public String getBaseUrl() {
        return "sandbox".equalsIgnoreCase(environment)
                ? "https://sandbox.safaricom.co.ke"
                : "https://api.safaricom.co.ke";
    }
}
```

---

## Step 2 — C2B DTOs

### `MpesaC2bRequest.java` (shared for both validation and confirmation)

Safaricom sends the same fields for both `/validate` and `/confirm`. Map them all.

```java
package com.newton.sundayschool.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class MpesaC2bRequest {

    @JsonProperty("TransactionType")
    private String transactionType;

    @JsonProperty("TransID")
    private String transId;

    @JsonProperty("TransTime")
    private String transTime;

    @JsonProperty("TransAmount")
    private String transAmount;

    @JsonProperty("BusinessShortCode")
    private String businessShortCode;

    @JsonProperty("BillRefNumber")
    private String billRefNumber;

    @JsonProperty("InvoiceNumber")
    private String invoiceNumber;

    @JsonProperty("OrgAccountBalance")
    private String orgAccountBalance;

    @JsonProperty("ThirdPartyTransID")
    private String thirdPartyTransId;

    @JsonProperty("MSISDN")
    private String msisdn;

    @JsonProperty("FirstName")
    private String firstName;

    @JsonProperty("MiddleName")
    private String middleName;

    @JsonProperty("LastName")
    private String lastName;
}
```

### `MpesaC2bResponse.java`

```java
package com.newton.sundayschool.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

@Data @Builder
public class MpesaC2bResponse {
    @JsonProperty("ResultCode")
    private String resultCode;
    @JsonProperty("ResultDesc")
    private String resultDesc;

    public static MpesaC2bResponse accepted() {
        return MpesaC2bResponse.builder()
                .resultCode("0")
                .resultDesc("Accepted")
                .build();
    }

    public static MpesaC2bResponse success() {
        return MpesaC2bResponse.builder()
                .resultCode("00000000")
                .resultDesc("Success")
                .build();
    }
}
```

---

## Step 3 — `MpesaCallbackService.java`

Handles both C2B and STK callbacks. C2B confirmation is implemented here; STK is added in WF-10.

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.request.MpesaC2bRequest;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.repository.PaymentRepository;
import com.newton.sundayschool.util.PhoneNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;

@Service
@RequiredArgsConstructor
@Slf4j
public class MpesaCallbackService {

    private final PaymentRepository paymentRepository;
    private final AllocationService allocationService;
    private final SmsService smsService;
    private final PhoneNormalizer phoneNormalizer;

    public void handleC2bConfirmation(MpesaC2bRequest req) {
        String transId = req.getTransId();

        // Idempotency check
        if (paymentRepository.existsByMpesaRef(transId)) {
            log.info("Duplicate C2B callback for TransID {}. Ignored.", transId);
            return;
        }

        String phone = phoneNormalizer.normalise(req.getMsisdn());
        BigDecimal amount = new BigDecimal(req.getTransAmount());

        Payment payment = Payment.builder()
                .phoneNumber(phone)
                .amount(amount)
                .mpesaRef(transId)
                .accountReference(req.getBillRefNumber() != null
                        ? req.getBillRefNumber().trim()
                        : null)
                .source(Payment.Source.C2B)
                .status(Payment.Status.PROCESSING)
                .receivedAt(parseTransTime(req.getTransTime()))
                .build();

        AllocationOutcome outcome = allocationService.processAllocation(payment);
        smsService.sendAllocationSms(phone, payment.getAmount(), outcome);
    }

    private OffsetDateTime parseTransTime(String transTime) {
        try {
            return OffsetDateTime.parse(transTime,
                    DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                            .withZone(java.time.ZoneOffset.UTC));
        } catch (Exception e) {
            log.warn("Could not parse TransTime '{}', using now()", transTime);
            return OffsetDateTime.now();
        }
    }
}
```

---

## Step 4 — `MpesaController.java`

Receives Safaricom webhook POSTs. Must respond within 5 seconds — processing is fast because
`SmsService` is async. Do **not** let exceptions from `handleC2bConfirmation` leak to
Safaricom — catch and log; always return the correct response code.

```java
package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.request.MpesaC2bRequest;
import com.newton.sundayschool.dto.response.MpesaC2bResponse;
import com.newton.sundayschool.service.MpesaCallbackService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/mpesa")
@RequiredArgsConstructor
@Slf4j
public class MpesaController {

    private final MpesaCallbackService callbackService;

    /**
     * Safaricom calls this before completing the transaction.
     * We always accept — edge cases are handled as UNALLOCATED.
     */
    @PostMapping("/c2b/validate")
    public ResponseEntity<MpesaC2bResponse> validateC2b(@RequestBody MpesaC2bRequest req) {
        log.debug("C2B validation for TransID: {}", req.getTransId());
        return ResponseEntity.ok(MpesaC2bResponse.accepted());
    }

    /**
     * Primary ingestion point — Safaricom calls this after successful transaction.
     * Must respond within 5 seconds with ResultCode 00000000.
     */
    @PostMapping("/c2b/confirm")
    public ResponseEntity<MpesaC2bResponse> confirmC2b(@RequestBody MpesaC2bRequest req) {
        log.info("C2B confirmation for TransID: {} amount: {} from: {}",
                req.getTransId(), req.getTransAmount(), req.getMsisdn());
        try {
            callbackService.handleC2bConfirmation(req);
        } catch (Exception e) {
            log.error("Error processing C2B confirmation for TransID: {}", req.getTransId(), e);
        }
        return ResponseEntity.ok(MpesaC2bResponse.success());
    }

    // STK callback endpoint is added in WF-10
}
```

---

## Step 5 — URL Registration Utility (Optional Admin Endpoint)

Safaricom requires a one-time URL registration before live C2B payments work. Add a protected
admin-callable endpoint that triggers registration:

`POST /api/mpesa/register-urls` → Protected, JWT required.

This calls Daraja's `POST /mpesa/c2b/v1/registerurl` with:
```json
{
  "ShortCode":       "600XXX",
  "ResponseType":    "Completed",
  "ConfirmationURL": "https://your-domain.com/api/mpesa/c2b/confirm",
  "ValidationURL":   "https://your-domain.com/api/mpesa/c2b/validate"
}
```

Implement `WebClientConfig.java` (needed for `WebClient` bean):

```java
package com.newton.sundayschool.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

    @Bean
    public WebClient.Builder webClientBuilder() {
        return WebClient.builder();
    }
}
```

The full Daraja OAuth + URL registration logic will be built in WF-10 (alongside STK Push,
which also requires OAuth). Keep the registration endpoint stubbed here if needed, and
complete its implementation in WF-10.

---

## Step 6 — Logging Configuration

Add structured log fields for every webhook. In `application.yml`:
```yaml
logging:
  level:
    com.newton.sundayschool.controller.MpesaController: INFO
    com.newton.sundayschool.service.MpesaCallbackService: INFO
```

---

## Acceptance Criteria

- `POST /api/mpesa/c2b/validate` with any JSON body returns:
  ```json
  { "ResultCode": "0", "ResultDesc": "Accepted" }
  ```
- `POST /api/mpesa/c2b/confirm` with a valid C2B payload creates a `payments` row and at
  least one `allocations` row (for a known parent/child).
- Sending the **same** C2B payload twice creates only one `payments` row (idempotency).
- A C2B payload from an unknown MSISDN creates a ghost `parents` row and sets
  `payment.status = UNALLOCATED` with `flag_reason = UNKNOWN_PHONE`.
- A C2B payload with `BillRefNumber = "BDAY"` routes to the birthday fund:
  - `special_funds.balance` increases by the payment amount.
  - A `special_fund_transactions` row is created with `direction = 'IN'`.
  - `payment.status = ALLOCATED`.
- All webhook endpoints return `200 OK` even when internal processing fails.
