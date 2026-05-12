# WF-09 — Payments API & Triage Queue

## Goal
Implement the admin-facing Payments API (list, get single, with filtering) and the Triage
system (list UNALLOCATED payments, manual resolution by admin).

## Prerequisites
- WF-07 (`AllocationService.resolveManually` exists)
- WF-08 (Payments are being created via M-Pesa webhooks)
- WF-05 (JWT security in place — all these endpoints are protected)

---

## Step 1 — Payment DTOs

### `PaymentResponse.java`
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data @Builder
public class PaymentResponse {
    private UUID id;
    private String mpesaRef;
    private String phoneNumber;
    private BigDecimal amount;
    private String accountReference;
    private String source;
    private String status;
    private String flagReason;
    private ParentSummary parent;
    private OffsetDateTime receivedAt;

    @Data @Builder
    public static class ParentSummary {
        private UUID id;
        private String name;
    }
}
```

### `AllocationResponse.java`
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data @Builder
public class AllocationResponse {
    private UUID paymentId;
    private String mpesaRef;
    private BigDecimal totalAmount;
    private List<AllocationItem> allocations;

    @Data @Builder
    public static class AllocationItem {
        private UUID id;
        private ChildSummary child;
        private BigDecimal amountAllocated;
        private String allocatedBy;
        private OffsetDateTime createdAt;
    }

    @Data @Builder
    public static class ChildSummary {
        private UUID id;
        private String firstName;
        private String lastName;
    }
}
```

### `TriagePaymentResponse.java`
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data @Builder
public class TriagePaymentResponse {
    private UUID id;
    private String mpesaRef;
    private String phoneNumber;
    private BigDecimal amount;
    private String accountReference;
    private String flagReason;
    private String source;
    private OffsetDateTime receivedAt;
    private ParentSummary parent;

    @Data @Builder
    public static class ParentSummary {
        private UUID id;
        private String name;
    }
}
```

### `ManualAllocationRequest.java`
```java
package com.newton.sundayschool.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Data
public class ManualAllocationRequest {

    @NotNull
    private UUID paymentId;

    @NotEmpty @Valid
    private List<AllocationItem> allocations;

    @Data
    public static class AllocationItem {
        @NotNull
        private UUID childId;
        @NotNull @Positive
        private BigDecimal amount;
    }
}
```

---

## Step 2 — `PaymentService.java`

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.dto.response.PaymentResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Allocation;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.repository.AllocationRepository;
import com.newton.sundayschool.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final AllocationRepository allocationRepository;

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> listPayments(
            Payment.Status status, Payment.Source source,
            LocalDate from, LocalDate to, int page, int size) {

        OffsetDateTime fromDt = from != null ? from.atStartOfDay().atOffset(ZoneOffset.UTC) : null;
        OffsetDateTime toDt   = to   != null ? to.atTime(LocalTime.MAX).atOffset(ZoneOffset.UTC) : null;

        Pageable pageable = PageRequest.of(page, size, Sort.by("receivedAt").descending());
        Page<Payment> payments = paymentRepository.findFiltered(status, source, fromDt, toDt, pageable);

        return PageResponse.<PaymentResponse>builder()
                .content(payments.getContent().stream().map(this::toResponse).collect(Collectors.toList()))
                .totalElements(payments.getTotalElements())
                .totalPages(payments.getTotalPages())
                .page(payments.getNumber())
                .size(payments.getSize())
                .build();
    }

    @Transactional(readOnly = true)
    public AllocationResponse getPaymentWithAllocations(UUID id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
        List<Allocation> allocs = allocationRepository.findByPaymentId(id);
        return AllocationResponse.builder()
                .paymentId(payment.getId())
                .mpesaRef(payment.getMpesaRef())
                .totalAmount(payment.getAmount())
                .allocations(allocs.stream().map(a -> AllocationResponse.AllocationItem.builder()
                        .id(a.getId())
                        .child(a.getChild() == null ? null :
                                AllocationResponse.ChildSummary.builder()
                                        .id(a.getChild().getId())
                                        .firstName(a.getChild().getFirstName())
                                        .lastName(a.getChild().getLastName())
                                        .build())
                        .amountAllocated(a.getAmountAllocated())
                        .allocatedBy(a.getAllocatedBy())
                        .createdAt(a.getCreatedAt())
                        .build()).collect(Collectors.toList()))
                .build();
    }

    PaymentResponse toResponse(Payment p) {
        return PaymentResponse.builder()
                .id(p.getId())
                .mpesaRef(p.getMpesaRef())
                .phoneNumber(p.getPhoneNumber())
                .amount(p.getAmount())
                .accountReference(p.getAccountReference())
                .source(p.getSource() != null ? p.getSource().name() : null)
                .status(p.getStatus() != null ? p.getStatus().name() : null)
                .flagReason(p.getFlagReason())
                .parent(p.getParent() == null ? null :
                        PaymentResponse.ParentSummary.builder()
                                .id(p.getParent().getId())
                                .name(p.getParent().getName())
                                .build())
                .receivedAt(p.getReceivedAt())
                .build();
    }
}
```

---

## Step 3 — `TriageService.java`

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.request.ManualAllocationRequest;
import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.dto.response.TriagePaymentResponse;
import com.newton.sundayschool.exception.AllocationException;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.repository.AllocationRepository;
import com.newton.sundayschool.repository.ChildRepository;
import com.newton.sundayschool.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TriageService {

    private final PaymentRepository paymentRepository;
    private final AllocationService allocationService;
    private final AllocationRepository allocationRepository;
    private final ChildRepository childRepository;
    private final SmsService smsService;
    private final PaymentService paymentService;

    @Transactional(readOnly = true)
    public List<TriagePaymentResponse> listUnallocated() {
        return paymentRepository
                .findByStatusOrderByReceivedAtAsc(Payment.Status.UNALLOCATED)
                .stream()
                .map(this::toTriageResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public AllocationResponse resolve(ManualAllocationRequest req) {
        Payment payment = paymentRepository.findById(req.getPaymentId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));

        if (payment.getStatus() != Payment.Status.UNALLOCATED) {
            throw new AllocationException("Payment is not in UNALLOCATED status");
        }

        // Validate: all childIds exist
        for (ManualAllocationRequest.AllocationItem item : req.getAllocations()) {
            if (!childRepository.existsById(item.getChildId())) {
                throw new ResourceNotFoundException("Child not found: " + item.getChildId());
            }
        }

        // Validate: sum of allocations equals payment amount (±0.01 tolerance)
        BigDecimal total = req.getAllocations().stream()
                .map(ManualAllocationRequest.AllocationItem::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (payment.getAmount().subtract(total).abs().compareTo(new BigDecimal("0.01")) > 0) {
            throw new AllocationException(
                    "Allocation sum " + total + " does not match payment amount " + payment.getAmount());
        }

        List<ManualChildAllocation> allocs = req.getAllocations().stream()
                .map(a -> new ManualChildAllocation(a.getChildId(), a.getAmount()))
                .collect(Collectors.toList());

        allocationService.resolveManually(payment, allocs);

        // Async SMS — inform parent that payment has been resolved
        smsService.sendAllocationSms(
                payment.getPhoneNumber(),
                payment.getAmount(),
                new AllocationOutcome.Allocated(
                        allocs.stream()
                                .map(a -> new ChildAllocation(a.childId(), a.amount()))
                                .toList()));

        return paymentService.getPaymentWithAllocations(payment.getId());
    }

    private TriagePaymentResponse toTriageResponse(Payment p) {
        return TriagePaymentResponse.builder()
                .id(p.getId())
                .mpesaRef(p.getMpesaRef())
                .phoneNumber(p.getPhoneNumber())
                .amount(p.getAmount())
                .accountReference(p.getAccountReference())
                .flagReason(p.getFlagReason())
                .source(p.getSource() != null ? p.getSource().name() : null)
                .receivedAt(p.getReceivedAt())
                .parent(p.getParent() == null ? null :
                        TriagePaymentResponse.ParentSummary.builder()
                                .id(p.getParent().getId())
                                .name(p.getParent().getName())
                                .build())
                .build();
    }
}
```

---

## Step 4 — `AllocationController.java`

```java
package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/allocations")
@RequiredArgsConstructor
public class AllocationController {

    private final PaymentService paymentService;

    @GetMapping("/payment/{paymentId}")
    public ResponseEntity<AllocationResponse> byPayment(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(paymentService.getPaymentWithAllocations(paymentId));
    }
}
```

---

## Step 5 — `PaymentController.java`

```java
package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.dto.response.PaymentResponse;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @GetMapping
    public ResponseEntity<PageResponse<PaymentResponse>> list(
            @RequestParam(required = false) Payment.Status status,
            @RequestParam(required = false) Payment.Source source,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(paymentService.listPayments(status, source, from, to, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> get(@PathVariable UUID id) {
        return ResponseEntity.ok(paymentService.getPaymentWithAllocations(id));
    }

    // STK Push endpoint is added in WF-10
}
```

---

## Step 6 — `TriageController.java`

```java
package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.request.ManualAllocationRequest;
import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.dto.response.TriagePaymentResponse;
import com.newton.sundayschool.service.TriageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/triage")
@RequiredArgsConstructor
public class TriageController {

    private final TriageService triageService;

    @GetMapping
    public ResponseEntity<List<TriagePaymentResponse>> list() {
        return ResponseEntity.ok(triageService.listUnallocated());
    }

    @PostMapping("/resolve")
    public ResponseEntity<AllocationResponse> resolve(
            @Valid @RequestBody ManualAllocationRequest req) {
        return ResponseEntity.ok(triageService.resolve(req));
    }
}
```

---

## Acceptance Criteria

- `GET /api/payments` returns a paginated list. Filter by `status=ALLOCATED` returns only
  ALLOCATED payments.
- `GET /api/payments/{id}` returns the payment with its allocations list.
- `GET /api/triage` returns only `UNALLOCATED` payments, sorted oldest first.
- `POST /api/triage/resolve` with correct amounts transitions payment to `ALLOCATED` and
  creates `allocations` rows with `allocated_by = 'ADMIN'`.
- `POST /api/triage/resolve` with amounts that don't sum to the payment total returns `422`.
- `POST /api/triage/resolve` on a payment that is already `ALLOCATED` returns `422`.
- `POST /api/triage/resolve` with a non-existent `childId` returns `404`.
