package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.request.CreateExpenseRequest;
import com.newton.sundayschool.dto.response.ExpenseResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Expense;
import com.newton.sundayschool.repository.ExpenseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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
        Page<Expense> result = expenseRepository.findFiltered(category, from, to, pageable);
        return PageResponse.<ExpenseResponse>builder()
                .content(result.getContent().stream().map(this::toResponse).collect(Collectors.toList()))
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .page(result.getNumber())
                .size(result.getSize())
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
