# WF-11 — SMS Integration (Africa's Talking)

## Goal
Implement `SmsService` using the Africa's Talking Java SDK. SMS is dispatched asynchronously
after every allocation outcome. Failures are logged as WARN and never propagate.

## Prerequisites
- WF-01 (Africa's Talking SDK in pom.xml)
- WF-07 (`AllocationOutcome` sealed interface/record exists)

---

## Step 1 — `AfricasTalkingConfig.java`

Bind AT properties and initialize the SDK singleton.

```java
package com.newton.sundayschool.config;

import com.africastalking.AfricasTalking;
import com.africastalking.SmsService;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "africastalking")
@Getter @Setter
public class AfricasTalkingConfig {

    private String apiKey;
    private String username;
    private String senderId;
    private String environment;

    @PostConstruct
    public void init() {
        AfricasTalking.initialize(username, apiKey);
    }

    @Bean
    public SmsService atSmsService() {
        return AfricasTalking.getService(SmsService.class);
    }
}
```

> If the Africa's Talking SDK is version 3.x, the initialization call may differ. Verify
> against the SDK JavaDoc for the version declared in pom.xml. Common alternatives:
> - `AfricasTalking.initialize(username, apiKey)` (most common)
> - Passing a `boolean sandbox` parameter if the SDK supports it

---

## Step 2 — `SmsService.java`

Async, fire-and-forget. Builds the correct template based on `AllocationOutcome` type.

```java
package com.newton.sundayschool.service;

import com.africastalking.SmsService;
import com.newton.sundayschool.config.AfricasTalkingConfig;
import com.newton.sundayschool.repository.ChildRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SmsService {

    private final SmsService atSmsService;
    private final AfricasTalkingConfig config;
    private final ChildRepository childRepository;

    @Async
    public void sendAllocationSms(String phone, BigDecimal amount, AllocationOutcome outcome) {
        try {
            String message = buildMessage(phone, amount, outcome);
            String recipient = "+" + phone; // AT expects E.164 format
            dispatch(recipient, message);
        } catch (Exception e) {
            log.warn("SMS dispatch failed for phone {}: {}", phone, e.getMessage());
        }
    }

    private String buildMessage(String phone, BigDecimal amount, AllocationOutcome outcome) {
        return switch (outcome) {
            case AllocationOutcome.Allocated allocated -> buildAllocatedMessage(amount, allocated);
            case AllocationOutcome.AllocatedBirthday ignored ->
                    "KES " + fmt(amount) + " received and added to the Birthday Fund. " +
                    "Thank you. - Grace Church SS";
            case AllocationOutcome.Unallocated ignored ->
                    "KES " + fmt(amount) + " received. Your payment is being reviewed and will " +
                    "be allocated shortly. For help contact your Sunday School admin. - Grace Church SS";
        };
    }

    private String buildAllocatedMessage(BigDecimal amount, AllocationOutcome.Allocated allocated) {
        List<ChildAllocation> allocs = allocated.childAllocations();
        if (allocs.size() == 1) {
            String childName = resolveChildName(allocs.get(0).childId());
            return "KES " + fmt(amount) + " received. Allocated to " + childName +
                   ". Thank you for supporting Sunday School. - Grace Church SS";
        }
        // Multiple children — list each
        String details = allocs.stream()
                .map(a -> resolveChildName(a.childId()) + " (KES " + fmt(a.amount()) + ")")
                .collect(Collectors.joining(", "));
        return "KES " + fmt(amount) + " received. Allocated: " + details +
               ". Thank you. - Grace Church SS";
    }

    private String resolveChildName(UUID childId) {
        return childRepository.findById(childId)
                .map(c -> c.getFirstName() + " " + c.getLastName())
                .orElse("your child");
    }

    private void dispatch(String recipient, String message) {
        try {
            String senderId = config.getSenderId();
            atSmsService.send(message, new String[]{ recipient }, senderId);
            log.info("SMS sent to {}: {}", recipient, message.substring(0, Math.min(50, message.length())));
        } catch (Exception e) {
            log.warn("AT SMS failure to {}: {}", recipient, e.getMessage());
        }
    }

    private String fmt(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }
}
```

---

## Step 3 — Async Thread Pool Configuration

Add a dedicated async executor for SMS so SMS processing doesn't block the main thread pool.
Add to `application.yml`:

```yaml
spring:
  task:
    execution:
      pool:
        core-size: 2
        max-size: 5
        queue-capacity: 50
      thread-name-prefix: sms-async-
```

---

## Step 4 — Verify `SmsService` Bean Name Conflict

There is a potential bean name conflict: both Spring and Africa's Talking have a class called
`SmsService`. The AT SDK bean is registered as `atSmsService` (see Step 1). In the Spring
`@Service` class, the injected field is typed as `com.africastalking.SmsService`. Ensure
the injection is done by type, not by name, to avoid ambiguity.

If there is still a conflict, add `@Qualifier("atSmsService")` on the constructor parameter
in `SmsService.java`.

Alternatively, rename the Spring service class to `SmsDispatchService` or `NotificationService`
and update all references in:
- `MpesaCallbackService`
- `TriageService`
- `AllocationService`

---

## Step 5 — Sandbox Testing

In sandbox mode, Africa's Talking does not send real SMS. Use the sandbox dashboard at
`https://account.africastalking.com` to view simulated messages.

The test recipient in sandbox is typically your AT sandbox phone number (registered in your AT
account). Confirm the sandbox SDK configuration by checking that `environment: sandbox` in
`application.yml` results in the SDK using sandbox endpoints.

---

## Acceptance Criteria

- After a successful C2B confirmation for a known single-child parent, the `SmsService.dispatch`
  method is called with Template A (single-child message).
- After a successful split across 2 children, Template B is used with both names and amounts.
- After a birthday fund routing, Template C is used.
- After an UNALLOCATED outcome, Template D is used.
- After admin triage resolution, Template A or B is dispatched.
- A simulated AT SDK failure (mock throwing exception) does NOT cause the allocation transaction
  to roll back — the allocation remains committed.
- All SMS calls are made in a separate thread (verify via thread name `sms-async-*` in logs).
