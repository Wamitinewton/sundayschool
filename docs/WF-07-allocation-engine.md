# WF-07 — Allocation Engine

## Goal
Implement `AllocationEngine` (pure decision logic) and `AllocationService` (transactional
persistence). This is the heart of the system — every M-Pesa payment flows through here.

## Prerequisites
- WF-03 (all entities)
- WF-04 (repositories: `ParentRepository`, `ChildRepository`, `PaymentRepository`,
  `AllocationRepository`, `SpecialFundRepository`)
- WF-06 (`ParentService.findOrCreateByPhone` for ghost parent creation)

---

## Step 1 — Domain Records (Allocation Results)

Create these in `com.newton.sundayschool.service`:

```java
package com.newton.sundayschool.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public sealed interface AllocationOutcome {
    record Allocated(List<ChildAllocation> childAllocations) implements AllocationOutcome {}
    record AllocatedBirthday(BigDecimal amount) implements AllocationOutcome {}
    record Unallocated(String flagReason) implements AllocationOutcome {}
}

record ChildAllocation(UUID childId, BigDecimal amount) {}
```

> Alternatively, use an `enum` and a `record AllocationResult(...)` if sealed interfaces are
> not desired. Either approach is acceptable — choose one and be consistent.

---

## Step 2 — Triage Flag Reason Constants

```java
package com.newton.sundayschool.service;

public final class FlagReason {
    public static final String UNKNOWN_PHONE         = "UNKNOWN_PHONE";
    public static final String NO_CHILDREN_LINKED    = "NO_CHILDREN_LINKED";
    public static final String AMBIGUOUS_REFERENCE   = "AMBIGUOUS_REFERENCE";
    public static final String CROSS_PARENT_REFERENCE = "CROSS_PARENT_REFERENCE";
    public static final String SPLIT_ERROR           = "SPLIT_ERROR";

    private FlagReason() {}
}
```

---

## Step 3 — `AllocationEngine.java`

A pure service — takes a payment's data and returns an `AllocationOutcome`. **Does not write
to the database.** Injected with `ParentRepository` and `ChildRepository` for lookups only.

### Decision Tree (implement exactly):

```
1. Normalise phone → 254XXXXXXXXX
2. Look up parent by phone_number
   → NOT FOUND: create ghost parent (phone only, name null), return Unallocated(UNKNOWN_PHONE)

3. Parent found → check account_reference (trimmed, uppercased):
   a. == "BDAY" → return AllocatedBirthday(amount)
   b. non-blank → fuzzy child name search within this parent's children
      - match found AND child.parent == this parent → return Allocated([full amount to that child])
      - match found AND child.parent != this parent → return Unallocated(CROSS_PARENT_REFERENCE)
      - no match → return Unallocated(AMBIGUOUS_REFERENCE)
   c. blank / null → fall through to step 4

4. Count this parent's children:
   - 0 children → return Unallocated(NO_CHILDREN_LINKED)
   - 1 child    → return Allocated([full amount to that child])
   - N ≥ 2 children:
       perChild = floor(amount / N)
       remainder = amount - (perChild * N)
       child[0] gets perChild + remainder, rest get perChild
       return Allocated([...N allocations])
```

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.model.Child;
import com.newton.sundayschool.model.Parent;
import com.newton.sundayschool.repository.ChildRepository;
import com.newton.sundayschool.repository.ParentRepository;
import com.newton.sundayschool.util.PhoneNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class AllocationEngine {

    private final ParentRepository parentRepository;
    private final ChildRepository childRepository;
    private final PhoneNormalizer phoneNormalizer;

    public AllocationOutcome decide(String rawPhone, BigDecimal amount, String accountReference) {
        String phone = phoneNormalizer.normalise(rawPhone);
        Optional<Parent> parentOpt = parentRepository.findByPhoneNumber(phone);

        if (parentOpt.isEmpty()) {
            log.info("Unknown phone: {} — flagging UNKNOWN_PHONE", phone);
            return new AllocationOutcome.Unallocated(FlagReason.UNKNOWN_PHONE);
        }

        Parent parent = parentOpt.get();
        String ref = accountReference != null ? accountReference.trim().toUpperCase() : "";

        // Step 3a — Birthday fund keyword
        if ("BDAY".equals(ref)) {
            return new AllocationOutcome.AllocatedBirthday(amount);
        }

        // Step 3b — Non-blank reference: try child name match
        if (!ref.isBlank()) {
            List<Child> matches = childRepository.findByParentIdAndNameFuzzy(parent.getId(), ref);
            if (!matches.isEmpty()) {
                Child match = matches.get(0);
                // Defensive: verify child belongs to this parent
                if (match.getParent() != null && match.getParent().getId().equals(parent.getId())) {
                    return new AllocationOutcome.Allocated(
                            List.of(new ChildAllocation(match.getId(), amount)));
                } else {
                    return new AllocationOutcome.Unallocated(FlagReason.CROSS_PARENT_REFERENCE);
                }
            }
            // Non-blank but no child match
            return new AllocationOutcome.Unallocated(FlagReason.AMBIGUOUS_REFERENCE);
        }

        // Step 4 — Blank reference: split by child count
        List<Child> children = childRepository.findByParentId(parent.getId());
        if (children.isEmpty()) {
            return new AllocationOutcome.Unallocated(FlagReason.NO_CHILDREN_LINKED);
        }
        if (children.size() == 1) {
            return new AllocationOutcome.Allocated(
                    List.of(new ChildAllocation(children.get(0).getId(), amount)));
        }

        // N ≥ 2 children — even split with remainder to first child
        return splitEvenly(children, amount);
    }

    private AllocationOutcome splitEvenly(List<Child> children, BigDecimal amount) {
        try {
            int n = children.size();
            BigDecimal perChild = amount.divide(BigDecimal.valueOf(n), 2, RoundingMode.FLOOR);
            BigDecimal remainder = amount.subtract(perChild.multiply(BigDecimal.valueOf(n)));
            List<ChildAllocation> allocations = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                BigDecimal share = (i == 0) ? perChild.add(remainder) : perChild;
                allocations.add(new ChildAllocation(children.get(i).getId(), share));
            }
            return new AllocationOutcome.Allocated(allocations);
        } catch (Exception e) {
            log.error("Split calculation error", e);
            return new AllocationOutcome.Unallocated(FlagReason.SPLIT_ERROR);
        }
    }
}
```

---

## Step 4 — `AllocationService.java`

Transactional orchestrator: persists the payment, calls the engine, persists the results, and
updates the payment status — all in one transaction.

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.model.*;
import com.newton.sundayschool.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AllocationService {

    private final AllocationEngine allocationEngine;
    private final PaymentRepository paymentRepository;
    private final AllocationRepository allocationRepository;
    private final ChildRepository childRepository;
    private final ParentRepository parentRepository;
    private final SpecialFundRepository specialFundRepository;
    private final SpecialFundTransactionRepository specialFundTransactionRepository;

    /**
     * Full ingestion pipeline for one payment. Called by MpesaCallbackService.
     * Returns the outcome so the caller can dispatch the correct SMS template.
     */
    @Transactional
    public AllocationOutcome processAllocation(Payment payment) {
        // Save the payment first (status = PROCESSING)
        payment = paymentRepository.save(payment);

        AllocationOutcome outcome = allocationEngine.decide(
                payment.getPhoneNumber(),
                payment.getAmount(),
                payment.getAccountReference());

        switch (outcome) {
            case AllocationOutcome.Allocated allocated -> {
                persistChildAllocations(payment, allocated.childAllocations(), "AUTO");
                linkParentToPayment(payment);
                payment.setStatus(Payment.Status.ALLOCATED);
            }
            case AllocationOutcome.AllocatedBirthday birthday -> {
                persistBirthdayAllocation(payment, birthday.amount());
                linkParentToPayment(payment);
                payment.setStatus(Payment.Status.ALLOCATED);
            }
            case AllocationOutcome.Unallocated unallocated -> {
                payment.setFlagReason(unallocated.flagReason());
                payment.setStatus(Payment.Status.UNALLOCATED);
                // Ensure ghost parent is linked
                if (FlagReason.UNKNOWN_PHONE.equals(unallocated.flagReason())) {
                    var ghost = parentRepository.findByPhoneNumber(payment.getPhoneNumber())
                            .orElseGet(() -> {
                                var p = Parent.builder()
                                        .phoneNumber(payment.getPhoneNumber())
                                        .build();
                                return parentRepository.save(p);
                            });
                    payment.setParent(ghost);
                }
            }
        }

        paymentRepository.save(payment);
        log.info("Payment {} processed → {}", payment.getMpesaRef(), payment.getStatus());
        return outcome;
    }

    /**
     * Manual allocation by admin — used by TriageService.
     */
    @Transactional
    public void resolveManually(Payment payment, List<ManualChildAllocation> allocations) {
        persistChildAllocations(payment,
                allocations.stream()
                        .map(a -> new ChildAllocation(a.childId(), a.amount()))
                        .toList(),
                "ADMIN");
        payment.setStatus(Payment.Status.ALLOCATED);
        payment.setFlagReason(null);
        paymentRepository.save(payment);
    }

    private void persistChildAllocations(Payment payment,
                                          List<ChildAllocation> childAllocations,
                                          String allocatedBy) {
        for (ChildAllocation ca : childAllocations) {
            Child child = childRepository.findById(ca.childId())
                    .orElseThrow(() -> new IllegalArgumentException("Child not found: " + ca.childId()));
            Allocation alloc = Allocation.builder()
                    .payment(payment)
                    .child(child)
                    .amountAllocated(ca.amount())
                    .allocatedBy(allocatedBy)
                    .build();
            allocationRepository.save(alloc);
        }
    }

    private void persistBirthdayAllocation(Payment payment, java.math.BigDecimal amount) {
        SpecialFund fund = specialFundRepository.findByName("BIRTHDAY")
                .orElseThrow(() -> new IllegalStateException("BIRTHDAY fund not found"));
        fund.setBalance(fund.getBalance().add(amount));
        specialFundRepository.save(fund);
        SpecialFundTransaction tx = SpecialFundTransaction.builder()
                .fund(fund)
                .payment(payment)
                .amount(amount)
                .direction("IN")
                .description("M-Pesa contribution routed to birthday fund")
                .build();
        specialFundTransactionRepository.save(tx);
    }

    private void linkParentToPayment(Payment payment) {
        if (payment.getParent() == null) {
            parentRepository.findByPhoneNumber(payment.getPhoneNumber())
                    .ifPresent(payment::setParent);
        }
    }
}

// Helper record for manual allocation input
record ManualChildAllocation(UUID childId, java.math.BigDecimal amount) {}
```

---

## Acceptance Criteria

- Unit-test `AllocationEngine.decide()` with no DB (mock repositories):
  - Unknown phone → `Unallocated(UNKNOWN_PHONE)`
  - Ref "BDAY" → `AllocatedBirthday`
  - Ref matching child name → `Allocated` with full amount to that child
  - Ref not matching → `Unallocated(AMBIGUOUS_REFERENCE)`
  - No ref, 1 child → `Allocated` with full amount
  - No ref, 3 children, KES 1000 → amounts sum to 1000 (334 + 333 + 333)
  - No ref, 0 children → `Unallocated(NO_CHILDREN_LINKED)`
- `AllocationService.processAllocation()` integration test (with embedded H2 or Testcontainers
  PostgreSQL): full round-trip saves payment, allocation rows, and sets correct status.
- Birthday allocation increments `special_funds.balance` and saves a `special_fund_transactions`
  row with `direction = 'IN'`.
