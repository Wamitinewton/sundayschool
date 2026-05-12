package com.newton.sundayschool.dto.response;

import com.newton.sundayschool.model.Expense;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class ExpenseResponse {
    private UUID id;
    private BigDecimal amount;
    private String description;
    private Expense.Category category;
    private LocalDate expenseDate;
    private String approvedBy;
    private OffsetDateTime createdAt;
}
