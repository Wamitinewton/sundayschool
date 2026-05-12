package com.newton.sundayschool.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.newton.sundayschool.config.SecurityConfig;
import com.newton.sundayschool.dto.request.CreateExpenseRequest;
import com.newton.sundayschool.dto.response.ExpenseResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Expense;
import com.newton.sundayschool.security.AdminUserDetailsService;
import com.newton.sundayschool.security.JwtTokenProvider;
import com.newton.sundayschool.service.ExpenseService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ExpenseController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class ExpenseControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    @MockitoBean ExpenseService expenseService;
    @MockitoBean JwtTokenProvider tokenProvider;
    @MockitoBean AdminUserDetailsService userDetailsService;

    @Test
    void list_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/expenses"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void list_authenticated_returnsPageStructure() throws Exception {
        when(expenseService.listExpenses(any(), any(), any(), any(Integer.class), any(Integer.class)))
                .thenReturn(emptyPage());

        mockMvc.perform(get("/api/expenses"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getById_withValidId_returns200() throws Exception {
        UUID id = UUID.randomUUID();
        when(expenseService.getExpense(id)).thenReturn(expenseResponse(id));

        mockMvc.perform(get("/api/expenses/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(250.00))
                .andExpect(jsonPath("$.category").value("SUPPLIES"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getById_withUnknownId_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(expenseService.getExpense(id))
                .thenThrow(new ResourceNotFoundException("Expense not found"));

        mockMvc.perform(get("/api/expenses/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Expense not found"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_withValidBody_returns201() throws Exception {
        CreateExpenseRequest req = validCreateRequest();
        when(expenseService.createExpense(any())).thenReturn(expenseResponse(UUID.randomUUID()));

        mockMvc.perform(post("/api/expenses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Chalk and markers"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_withNegativeAmount_returns400() throws Exception {
        CreateExpenseRequest req = validCreateRequest();
        req.setAmount(new BigDecimal("-100.00"));

        mockMvc.perform(post("/api/expenses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_withMissingDescription_returns400() throws Exception {
        CreateExpenseRequest req = validCreateRequest();
        req.setDescription("");

        mockMvc.perform(post("/api/expenses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_withMissingCategory_returns400() throws Exception {
        CreateExpenseRequest req = validCreateRequest();
        req.setCategory(null);

        mockMvc.perform(post("/api/expenses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_withValidId_returns204() throws Exception {
        UUID id = UUID.randomUUID();
        doNothing().when(expenseService).deleteExpense(id);

        mockMvc.perform(delete("/api/expenses/{id}", id))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_withUnknownId_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new ResourceNotFoundException("Expense not found"))
                .when(expenseService).deleteExpense(id);

        mockMvc.perform(delete("/api/expenses/{id}", id))
                .andExpect(status().isNotFound());
    }

    private ExpenseResponse expenseResponse(UUID id) {
        return ExpenseResponse.builder()
                .id(id)
                .amount(new BigDecimal("250.00"))
                .description("Chalk and markers")
                .category(Expense.Category.SUPPLIES)
                .expenseDate(LocalDate.of(2025, 5, 1))
                .createdAt(OffsetDateTime.now())
                .build();
    }

    private PageResponse<ExpenseResponse> emptyPage() {
        return PageResponse.<ExpenseResponse>builder()
                .content(List.of())
                .totalElements(0L)
                .totalPages(0)
                .page(0)
                .size(20)
                .build();
    }

    private CreateExpenseRequest validCreateRequest() {
        CreateExpenseRequest req = new CreateExpenseRequest();
        req.setAmount(new BigDecimal("250.00"));
        req.setDescription("Chalk and markers");
        req.setCategory(Expense.Category.SUPPLIES);
        req.setExpenseDate(LocalDate.now());
        return req;
    }
}
