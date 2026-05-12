# WF-13 — Birthday Fund Module

## Goal
Implement the Birthday Fund endpoints: list children with birthdays in the current month, and
fetch the birthday fund balance with recent deposits. The birthday routing itself is already
done inside `AllocationEngine` and `AllocationService` — this workflow adds the query APIs.

## Prerequisites
- WF-07 (`AllocationService` and birthday fund persistence are complete)
- WF-03 (`SpecialFund`, `SpecialFundTransaction` entities)
- WF-04 (`SpecialFundRepository`, `SpecialFundTransactionRepository`, `ChildRepository`)

---

## Step 1 — Birthday Response DTOs

### `BirthdayResponse.java`
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data @Builder
public class BirthdayResponse {
    private String month;
    private List<BirthdayChild> birthdays;

    @Data @Builder
    public static class BirthdayChild {
        private UUID id;
        private String name;
        private LocalDate birthDate;
        private int age;
        private long daysUntil;
    }
}
```

### `BirthdayFundResponse.java`
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data @Builder
public class BirthdayFundResponse {
    private BigDecimal balance;
    private List<RecentDeposit> recentDeposits;

    @Data @Builder
    public static class RecentDeposit {
        private UUID id;
        private BigDecimal amount;
        private OffsetDateTime receivedAt;
    }
}
```

---

## Step 2 — `BirthdayService.java`

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.BirthdayFundResponse;
import com.newton.sundayschool.dto.response.BirthdayResponse;
import com.newton.sundayschool.model.SpecialFundTransaction;
import com.newton.sundayschool.repository.ChildRepository;
import com.newton.sundayschool.repository.SpecialFundRepository;
import com.newton.sundayschool.repository.SpecialFundTransactionRepository;
import com.newton.sundayschool.util.DateUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BirthdayService {

    private final ChildRepository childRepository;
    private final SpecialFundRepository specialFundRepository;
    private final SpecialFundTransactionRepository specialFundTransactionRepository;
    private final DateUtil dateUtil;

    @Transactional(readOnly = true)
    public BirthdayResponse getBirthdaysThisMonth() {
        int month = LocalDate.now().getMonthValue();
        String monthLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));

        var birthdays = childRepository.findByBirthMonth(month).stream()
                .map(c -> BirthdayResponse.BirthdayChild.builder()
                        .id(c.getId())
                        .name(c.getFirstName() + " " + c.getLastName())
                        .birthDate(c.getDateOfBirth())
                        .age(dateUtil.calculateAge(c.getDateOfBirth()))
                        .daysUntil(dateUtil.daysUntilNextBirthday(c.getDateOfBirth()))
                        .build())
                .collect(Collectors.toList());

        return BirthdayResponse.builder()
                .month(monthLabel)
                .birthdays(birthdays)
                .build();
    }

    @Transactional(readOnly = true)
    public BirthdayFundResponse getBirthdayFund() {
        var fund = specialFundRepository.findByName("BIRTHDAY")
                .orElseThrow(() -> new IllegalStateException("BIRTHDAY fund not found"));

        var fundId = fund.getId();
        var recentDeposits = specialFundTransactionRepository
                .findTop10ByFundIdOrderByTransactedAtDesc(fundId).stream()
                .filter(tx -> "IN".equals(tx.getDirection()))
                .map(tx -> BirthdayFundResponse.RecentDeposit.builder()
                        .id(tx.getId())
                        .amount(tx.getAmount())
                        .receivedAt(tx.getTransactedAt())
                        .build())
                .collect(Collectors.toList());

        return BirthdayFundResponse.builder()
                .balance(fund.getBalance())
                .recentDeposits(recentDeposits)
                .build();
    }
}
```

---

## Step 3 — `BirthdayController.java`

```java
package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.response.BirthdayFundResponse;
import com.newton.sundayschool.dto.response.BirthdayResponse;
import com.newton.sundayschool.service.BirthdayService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/birthdays")
@RequiredArgsConstructor
public class BirthdayController {

    private final BirthdayService birthdayService;

    @GetMapping
    public ResponseEntity<BirthdayResponse> getBirthdays() {
        return ResponseEntity.ok(birthdayService.getBirthdaysThisMonth());
    }

    @GetMapping("/fund")
    public ResponseEntity<BirthdayFundResponse> getFund() {
        return ResponseEntity.ok(birthdayService.getBirthdayFund());
    }
}
```

---

## Step 4 — Birthday Fund Expense (Future Phase Stub)

The PROJECT.md mentions a future `POST /api/birthdays/fund/expense` endpoint to record
withdrawals from the birthday fund (e.g., for a birthday cake). Implement as a stub now so
the frontend can integrate:

```java
@PostMapping("/fund/expense")
public ResponseEntity<?> recordFundExpense(@RequestBody java.util.Map<String, Object> req) {
    // Phase 2 implementation: debit birthday fund, save SpecialFundTransaction (direction=OUT)
    return ResponseEntity.status(501).body(java.util.Map.of("error", "Not yet implemented"));
}
```

When implementing fully, the service must:
1. Look up the BIRTHDAY fund.
2. Check `fund.balance >= amount`. Reject if insufficient.
3. Subtract `amount` from `fund.balance` and save.
4. Create a `SpecialFundTransaction` with `direction = 'OUT'`, `description`, and optional
   `payment_id = null`.

---

## Acceptance Criteria

- `GET /api/birthdays` returns children whose birth month matches the current calendar month.
- `daysUntil` is `0` if the birthday is today, positive for future dates.
- `GET /api/birthdays/fund` returns the current BIRTHDAY fund balance.
- After a C2B payment with `BillRefNumber = "BDAY"`, `GET /api/birthdays/fund` shows an
  increased balance and a new `recentDeposits` entry.
- Children with no birthdays in the current month return an empty `birthdays` array.
- `GET /api/birthdays/fund` returns `balance = 0.00` if no birthday payments have been made.
