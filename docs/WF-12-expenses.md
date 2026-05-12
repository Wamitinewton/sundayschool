# WF-12 — Expenses CRUD

## Goal
Implement the Expenses API: admin records, lists, and deletes expenses. Expenses are standalone
records with no foreign key — they represent money spent from the general fund.

## Prerequisites
- WF-05 (JWT security — all endpoints are protected)
- WF-03 (`Expense` entity with `Category` enum)
- WF-04 (`ExpenseRepository`)

---

## Step 1 — Expense DTOs

### `CreateExpenseRequest.java`
```java
package com.newton.sundayschool.dto.request;

import com.newton.sundayschool.model.Expense;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class CreateExpenseRequest {

    @NotNull @Positive @DecimalMax("1000000.00")
    private BigDecimal amount;

    @NotBlank
    private String description;

    @NotNull
    private Expense.Category category;

    @NotNull @PastOrPresent
    private LocalDate expenseDate;

    private String approvedBy;
}
```

### `ExpenseResponse.java`
```java
package com.newton.sundayschool.dto.response;

import com.newton.sundayschool.model.Expense;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data @Builder
public class ExpenseResponse {
    private UUID id;
    private BigDecimal amount;
    private String description;
    private Expense.Category category;
    private LocalDate expenseDate;
    private String approvedBy;
    private OffsetDateTime createdAt;
}
```

---

## Step 2 — `ExpenseService.java`

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.request.CreateExpenseRequest;
import com.newton.sundayschool.dto.response.ExpenseResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Expense;
import com.newton.sundayschool.repository.ExpenseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ExpenseService {

    private final ExpenseRepository expenseRepository;

    @Transactional(readOnly = true)
    public PageResponse<ExpenseResponse> listExpenses(
            Expense.Category category, LocalDate from, LocalDate to, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("expenseDate").descending());
        Page<Expense> expenses = expenseRepository.findFiltered(category, from, to, pageable);
        return PageResponse.<ExpenseResponse>builder()
                .content(expenses.getContent().stream().map(this::toResponse).collect(Collectors.toList()))
                .totalElements(expenses.getTotalElements())
                .totalPages(expenses.getTotalPages())
                .page(expenses.getNumber())
                .size(expenses.getSize())
                .build();
    }

    @Transactional(readOnly = true)
    public ExpenseResponse getExpense(UUID id) {
        return toResponse(expenseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found")));
    }

    @Transactional
    public ExpenseResponse createExpense(CreateExpenseRequest req) {
        Expense expense = Expense.builder()
                .amount(req.getAmount())
                .description(req.getDescription())
                .category(req.getCategory())
                .expenseDate(req.getExpenseDate())
                .approvedBy(req.getApprovedBy())
                .build();
        return toResponse(expenseRepository.save(expense));
    }

    @Transactional
    public void deleteExpense(UUID id) {
        if (!expenseRepository.existsById(id)) {
            throw new ResourceNotFoundException("Expense not found");
        }
        expenseRepository.deleteById(id);
    }

    private ExpenseResponse toResponse(Expense e) {
        return ExpenseResponse.builder()
                .id(e.getId())
                .amount(e.getAmount())
                .description(e.getDescription())
                .category(e.getCategory())
                .expenseDate(e.getExpenseDate())
                .approvedBy(e.getApprovedBy())
                .createdAt(e.getCreatedAt())
                .build();
    }
}
```

---

## Step 3 — `ExpenseController.java`

```java
package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.request.CreateExpenseRequest;
import com.newton.sundayschool.dto.response.ExpenseResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.model.Expense;
import com.newton.sundayschool.service.ExpenseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/expenses")
@RequiredArgsConstructor
public class ExpenseController {

    private final ExpenseService expenseService;

    @GetMapping
    public ResponseEntity<PageResponse<ExpenseResponse>> list(
            @RequestParam(required = false) Expense.Category category,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(expenseService.listExpenses(category, from, to, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ExpenseResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(expenseService.getExpense(id));
    }

    @PostMapping
    public ResponseEntity<ExpenseResponse> create(@Valid @RequestBody CreateExpenseRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.createExpense(req));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        expenseService.deleteExpense(id);
        return ResponseEntity.noContent().build();
    }
}
```

---

## Acceptance Criteria

- `POST /api/expenses` creates an expense row and returns `201` with the full response.
- `GET /api/expenses?category=SUPPLIES&from=2025-01-01&to=2025-12-31` returns only matching
  expenses, paginated.
- `GET /api/expenses/{id}` returns a single expense or `404`.
- `DELETE /api/expenses/{id}` removes the expense and returns `204`.
- `DELETE /api/expenses/{nonExistentId}` returns `404`.
- `POST /api/expenses` with `amount = -100` or missing required fields returns `400`.
- Expenses are sorted by `expenseDate` descending in list responses.
