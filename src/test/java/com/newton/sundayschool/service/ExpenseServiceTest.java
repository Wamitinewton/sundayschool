package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.request.CreateExpenseRequest;
import com.newton.sundayschool.dto.response.ExpenseResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Expense;
import com.newton.sundayschool.repository.ExpenseRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceTest {

    @Mock private ExpenseRepository expenseRepository;

    @InjectMocks
    private ExpenseService expenseService;

    @Test
    void listExpenses_withNoFilter_returnsAllExpenses() {
        Expense expense = expense(UUID.randomUUID());
        when(expenseRepository.findFiltered(any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(expense)));

        PageResponse<ExpenseResponse> result = expenseService.listExpenses(null, null, null, 0, 20);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    void listExpenses_withCategoryFilter_passesFilterToRepository() {
        when(expenseRepository.findFiltered(any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        expenseService.listExpenses(Expense.Category.SUPPLIES, null, null, 0, 20);

        verify(expenseRepository).findFiltered(
                any(Expense.Category.class), any(), any(), any(Pageable.class));
    }

    @Test
    void getExpense_withExistingId_returnsResponse() {
        UUID id = UUID.randomUUID();
        when(expenseRepository.findById(id)).thenReturn(Optional.of(expense(id)));

        ExpenseResponse response = expenseService.getExpense(id);

        assertThat(response.getId()).isEqualTo(id);
        assertThat(response.getAmount()).isEqualByComparingTo("250.00");
        assertThat(response.getCategory()).isEqualTo(Expense.Category.SUPPLIES);
    }

    @Test
    void getExpense_withUnknownId_throwsResourceNotFoundException() {
        UUID id = UUID.randomUUID();
        when(expenseRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> expenseService.getExpense(id))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Expense not found");
    }

    @Test
    void createExpense_withValidRequest_persistsAndReturnsResponse() {
        CreateExpenseRequest req = createRequest();
        Expense saved = expense(UUID.randomUUID());
        when(expenseRepository.save(any(Expense.class))).thenReturn(saved);

        ExpenseResponse response = expenseService.createExpense(req);

        assertThat(response.getAmount()).isEqualByComparingTo("250.00");
        assertThat(response.getDescription()).isEqualTo("Chalk and markers");
        verify(expenseRepository).save(any(Expense.class));
    }

    @Test
    void deleteExpense_withExistingId_deletesSuccessfully() {
        UUID id = UUID.randomUUID();
        when(expenseRepository.existsById(id)).thenReturn(true);

        expenseService.deleteExpense(id);

        verify(expenseRepository).deleteById(id);
    }

    @Test
    void deleteExpense_withUnknownId_throwsResourceNotFoundException() {
        UUID id = UUID.randomUUID();
        when(expenseRepository.existsById(id)).thenReturn(false);

        assertThatThrownBy(() -> expenseService.deleteExpense(id))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(expenseRepository, never()).deleteById(any());
    }

    private Expense expense(UUID id) {
        return Expense.builder()
                .id(id)
                .amount(new BigDecimal("250.00"))
                .description("Chalk and markers")
                .category(Expense.Category.SUPPLIES)
                .expenseDate(LocalDate.of(2025, 5, 1))
                .approvedBy("Pastor John")
                .createdAt(OffsetDateTime.now())
                .build();
    }

    private CreateExpenseRequest createRequest() {
        CreateExpenseRequest req = new CreateExpenseRequest();
        req.setAmount(new BigDecimal("250.00"));
        req.setDescription("Chalk and markers");
        req.setCategory(Expense.Category.SUPPLIES);
        req.setExpenseDate(LocalDate.of(2025, 5, 1));
        req.setApprovedBy("Pastor John");
        return req;
    }
}
