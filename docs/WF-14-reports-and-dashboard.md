# WF-14 — Reports & Dashboard

## Goal
Implement the Dashboard metrics endpoint and all Report endpoints. All aggregations use
database-level queries (not in-memory computation) for efficiency.

## Prerequisites
- WF-04 (all repositories with aggregate queries)
- WF-07 (allocations and special fund transactions are being created)
- WF-12 (expenses exist)

---

## Step 1 — Dashboard Response DTO

```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data @Builder
public class DashboardResponse {
    private BigDecimal totalGeneralContributions;
    private BigDecimal birthdayFundBalance;
    private long pendingTriageCount;
    private List<ActivityItem> recentActivity;

    @Data @Builder
    public static class ActivityItem {
        private UUID id;
        private String description;
        private OffsetDateTime timestamp;
        private String type; // "ALLOCATION" | "BIRTHDAY" | "TRIAGE" | "EXPENSE"
    }
}
```

---

## Step 2 — Report Response DTOs

### `SummaryReportResponse.java`
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data @Builder
public class SummaryReportResponse {
    private BigDecimal totalContributions;
    private BigDecimal totalExpenses;
    private BigDecimal netBalance;
    private BigDecimal birthdayFundBalance;
    private Period period;

    @Data @Builder
    public static class Period {
        private LocalDate from;
        private LocalDate to;
    }
}
```

### `MonthlyReportResponse.java`
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.math.BigDecimal;
import java.util.List;

@Data @Builder
public class MonthlyReportResponse {
    private int year;
    private List<MonthEntry> months;

    @Data @Builder
    public static class MonthEntry {
        private String month;           // "2025-01"
        private BigDecimal contributions;
        private BigDecimal expenses;
        private BigDecimal net;
    }
}
```

### `ChildReportResponse.java`
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data @Builder
public class ChildReportResponse {
    private UUID childId;
    private String childName;
    private BigDecimal totalAllocated;
    private List<AllocationEntry> allocations;

    @Data @Builder
    public static class AllocationEntry {
        private UUID allocationId;
        private BigDecimal amount;
        private String allocatedBy;
        private OffsetDateTime createdAt;
        private String mpesaRef;
    }
}
```

### `ParentReportResponse.java`
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data @Builder
public class ParentReportResponse {
    private UUID parentId;
    private String parentName;
    private String phoneNumber;
    private BigDecimal totalPaid;
    private List<PaymentEntry> payments;

    @Data @Builder
    public static class PaymentEntry {
        private UUID paymentId;
        private String mpesaRef;
        private BigDecimal amount;
        private String status;
        private OffsetDateTime receivedAt;
    }
}
```

---

## Step 3 — `DashboardService.java`

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.DashboardResponse;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final AllocationRepository allocationRepository;
    private final SpecialFundRepository specialFundRepository;
    private final PaymentRepository paymentRepository;
    private final ExpenseRepository expenseRepository;

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard() {
        var totalContrib = allocationRepository.totalGeneralContributions();
        var birthdayBalance = specialFundRepository.findByName("BIRTHDAY")
                .map(f -> f.getBalance())
                .orElse(java.math.BigDecimal.ZERO);
        long triageCount = paymentRepository.countByStatus(Payment.Status.UNALLOCATED);

        List<DashboardResponse.ActivityItem> activity = buildRecentActivity();

        return DashboardResponse.builder()
                .totalGeneralContributions(totalContrib)
                .birthdayFundBalance(birthdayBalance)
                .pendingTriageCount(triageCount)
                .recentActivity(activity)
                .build();
    }

    private List<DashboardResponse.ActivityItem> buildRecentActivity() {
        List<DashboardResponse.ActivityItem> items = new ArrayList<>();

        // Recent allocated payments
        paymentRepository.findTop10ByStatusOrderByReceivedAtDesc(Payment.Status.ALLOCATED)
                .forEach(p -> items.add(DashboardResponse.ActivityItem.builder()
                        .id(p.getId())
                        .description(buildPaymentDescription(p))
                        .timestamp(p.getReceivedAt())
                        .type("ALLOCATION")
                        .build()));

        // Recent triage (unallocated) items
        paymentRepository.findTop5ByStatusOrderByReceivedAtDesc(Payment.Status.UNALLOCATED)
                .forEach(p -> items.add(DashboardResponse.ActivityItem.builder()
                        .id(p.getId())
                        .description("Unallocated payment flagged: KES " +
                                p.getAmount() + " from " + p.getPhoneNumber())
                        .timestamp(p.getReceivedAt())
                        .type("TRIAGE")
                        .build()));

        items.sort(Comparator.comparing(DashboardResponse.ActivityItem::getTimestamp).reversed());
        return items.subList(0, Math.min(10, items.size()));
    }

    private String buildPaymentDescription(Payment p) {
        return "KES " + p.getAmount() + " received — ref: " +
               (p.getAccountReference() != null ? p.getAccountReference() : "auto-split") +
               " from " + p.getPhoneNumber();
    }
}
```

> Add to `PaymentRepository`:
> ```java
> List<Payment> findTop10ByStatusOrderByReceivedAtDesc(Payment.Status status);
> List<Payment> findTop5ByStatusOrderByReceivedAtDesc(Payment.Status status);
> long countByStatus(Payment.Status status);
> ```

---

## Step 4 — `ReportService.java`

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.*;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final AllocationRepository allocationRepository;
    private final ExpenseRepository expenseRepository;
    private final SpecialFundRepository specialFundRepository;
    private final ChildRepository childRepository;
    private final ParentRepository parentRepository;
    private final PaymentRepository paymentRepository;

    @Transactional(readOnly = true)
    public SummaryReportResponse getSummary() {
        BigDecimal totalContributions = allocationRepository.totalGeneralContributions();
        BigDecimal totalExpenses      = expenseRepository.sumAllExpenses();
        BigDecimal birthdayBalance    = specialFundRepository.findByName("BIRTHDAY")
                .map(f -> f.getBalance()).orElse(BigDecimal.ZERO);

        return SummaryReportResponse.builder()
                .totalContributions(totalContributions)
                .totalExpenses(totalExpenses)
                .netBalance(totalContributions.subtract(totalExpenses))
                .birthdayFundBalance(birthdayBalance)
                .period(SummaryReportResponse.Period.builder()
                        .from(LocalDate.of(2000, 1, 1))
                        .to(LocalDate.now())
                        .build())
                .build();
    }

    @Transactional(readOnly = true)
    public MonthlyReportResponse getMonthly(int year) {
        List<Object[]> contribRows = allocationRepository.monthlyContributions(year);
        List<Object[]> expenseRows = expenseRepository.monthlyExpenses(year);

        // Build month → contributions map
        Map<String, BigDecimal> contribMap = new LinkedHashMap<>();
        for (Object[] row : contribRows) {
            String month = row[0].toString().substring(0, 7); // "2025-01"
            contribMap.put(month, ((Number) row[1]).doubleValue() > 0
                    ? BigDecimal.valueOf(((Number) row[1]).doubleValue()) : BigDecimal.ZERO);
        }

        // Build month → expenses map
        Map<String, BigDecimal> expenseMap = new HashMap<>();
        for (Object[] row : expenseRows) {
            String month = row[0].toString().substring(0, 7);
            expenseMap.put(month, BigDecimal.valueOf(((Number) row[1]).doubleValue()));
        }

        List<MonthlyReportResponse.MonthEntry> months = new ArrayList<>();
        Set<String> allMonths = new LinkedHashSet<>();
        allMonths.addAll(contribMap.keySet());
        allMonths.addAll(expenseMap.keySet());

        for (String month : allMonths) {
            BigDecimal contrib = contribMap.getOrDefault(month, BigDecimal.ZERO);
            BigDecimal expense = expenseMap.getOrDefault(month, BigDecimal.ZERO);
            months.add(MonthlyReportResponse.MonthEntry.builder()
                    .month(month)
                    .contributions(contrib)
                    .expenses(expense)
                    .net(contrib.subtract(expense))
                    .build());
        }

        months.sort(Comparator.comparing(MonthlyReportResponse.MonthEntry::getMonth).reversed());

        return MonthlyReportResponse.builder().year(year).months(months).build();
    }

    @Transactional(readOnly = true)
    public ChildReportResponse getChildReport(java.util.UUID childId) {
        var child = childRepository.findById(childId)
                .orElseThrow(() -> new ResourceNotFoundException("Child not found"));
        var allocations = allocationRepository.findByChildIdOrderByCreatedAtDesc(childId);
        BigDecimal total = allocationRepository.sumByChildId(childId);

        var entries = allocations.stream().map(a ->
                ChildReportResponse.AllocationEntry.builder()
                        .allocationId(a.getId())
                        .amount(a.getAmountAllocated())
                        .allocatedBy(a.getAllocatedBy())
                        .createdAt(a.getCreatedAt())
                        .mpesaRef(a.getPayment().getMpesaRef())
                        .build()).collect(Collectors.toList());

        return ChildReportResponse.builder()
                .childId(child.getId())
                .childName(child.getFirstName() + " " + child.getLastName())
                .totalAllocated(total)
                .allocations(entries)
                .build();
    }

    @Transactional(readOnly = true)
    public ParentReportResponse getParentReport(java.util.UUID parentId) {
        var parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new ResourceNotFoundException("Parent not found"));
        var payments = paymentRepository.findByParentIdOrderByReceivedAtDesc(parentId);
        BigDecimal total = payments.stream()
                .map(p -> p.getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        var entries = payments.stream().map(p ->
                ParentReportResponse.PaymentEntry.builder()
                        .paymentId(p.getId())
                        .mpesaRef(p.getMpesaRef())
                        .amount(p.getAmount())
                        .status(p.getStatus().name())
                        .receivedAt(p.getReceivedAt())
                        .build()).collect(Collectors.toList());

        return ParentReportResponse.builder()
                .parentId(parent.getId())
                .parentName(parent.getName())
                .phoneNumber(parent.getPhoneNumber())
                .totalPaid(total)
                .payments(entries)
                .build();
    }
}
```

> Add to `AllocationRepository`:
> ```java
> List<Allocation> findByChildIdOrderByCreatedAtDesc(UUID childId);
> ```
>
> Add to `PaymentRepository`:
> ```java
> List<Payment> findByParentIdOrderByReceivedAtDesc(UUID parentId);
> ```

---

## Step 5 — `DashboardController.java`

```java
package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.response.DashboardResponse;
import com.newton.sundayschool.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @GetMapping
    public ResponseEntity<DashboardResponse> getDashboard() {
        return ResponseEntity.ok(dashboardService.getDashboard());
    }
}
```

---

## Step 6 — `ReportController.java`

```java
package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.response.*;
import com.newton.sundayschool.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/summary")
    public ResponseEntity<SummaryReportResponse> summary() {
        return ResponseEntity.ok(reportService.getSummary());
    }

    @GetMapping("/monthly")
    public ResponseEntity<MonthlyReportResponse> monthly(
            @RequestParam(defaultValue = "#{T(java.time.LocalDate).now().getYear()}") int year) {
        return ResponseEntity.ok(reportService.getMonthly(year));
    }

    @GetMapping("/child/{childId}")
    public ResponseEntity<ChildReportResponse> childReport(@PathVariable UUID childId) {
        return ResponseEntity.ok(reportService.getChildReport(childId));
    }

    @GetMapping("/parent/{parentId}")
    public ResponseEntity<ParentReportResponse> parentReport(@PathVariable UUID parentId) {
        return ResponseEntity.ok(reportService.getParentReport(parentId));
    }
}
```

---

## Acceptance Criteria

- `GET /api/dashboard` returns non-null values for all top-level fields.
- `pendingTriageCount` matches the number of rows with `status = UNALLOCATED`.
- `totalGeneralContributions` increases after each successful allocation.
- `birthdayFundBalance` increases after a BIRTHDAY payment.
- `GET /api/reports/summary` returns `netBalance = totalContributions - totalExpenses`.
- `GET /api/reports/monthly?year=2025` groups contributions and expenses by calendar month.
- `GET /api/reports/child/{id}` returns all allocations for that child with `totalAllocated`.
- `GET /api/reports/parent/{id}` returns all payments made by that parent with `totalPaid`.
- `GET /api/reports/child/{nonExistentId}` returns `404`.
