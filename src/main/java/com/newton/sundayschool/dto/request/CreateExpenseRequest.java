package com.newton.sundayschool.dto.request;

import com.newton.sundayschool.model.Expense;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class CreateExpenseRequest {

    @NotNull
    @Positive
    @DecimalMax("1000000.00")
    private BigDecimal amount;

    @NotBlank
    private String description;

    @NotNull
    private Expense.Category category;

    @NotNull
    @jakarta.validation.constraints.PastOrPresent
    private LocalDate expenseDate;

    private String approvedBy;
}
