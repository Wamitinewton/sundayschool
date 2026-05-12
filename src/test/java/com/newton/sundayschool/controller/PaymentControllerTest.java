package com.newton.sundayschool.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.newton.sundayschool.config.SecurityConfig;
import com.newton.sundayschool.dto.request.StkPushRequest;
import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.dto.response.PaymentResponse;
import com.newton.sundayschool.dto.response.StkPushInitiateResponse;
import com.newton.sundayschool.security.AdminUserDetailsService;
import com.newton.sundayschool.security.JwtTokenProvider;
import com.newton.sundayschool.service.PaymentService;
import com.newton.sundayschool.service.StkPushService;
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
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class PaymentControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    @MockitoBean PaymentService paymentService;
    @MockitoBean StkPushService stkPushService;
    @MockitoBean JwtTokenProvider tokenProvider;
    @MockitoBean AdminUserDetailsService userDetailsService;

    @Test
    @WithMockUser(roles = "ADMIN")
    void list_authenticated_returnsPaginatedPayments() throws Exception {
        PageResponse<PaymentResponse> page = PageResponse.<PaymentResponse>builder()
                .content(List.of(paymentResponse()))
                .totalElements(1L)
                .totalPages(1)
                .page(0)
                .size(20)
                .build();
        when(paymentService.listPayments(any(), any(), any(), any(), any(Integer.class), any(Integer.class)))
                .thenReturn(page);

        mockMvc.perform(get("/api/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].mpesaRef").value("TXN001"));
    }

    @Test
    void list_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/payments"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void get_withValidId_returnsAllocationResponse() throws Exception {
        UUID id = UUID.randomUUID();
        AllocationResponse response = AllocationResponse.builder()
                .paymentId(id)
                .mpesaRef("TXN001")
                .totalAmount(new BigDecimal("500.00"))
                .allocations(List.of())
                .build();
        when(paymentService.getPaymentWithAllocations(id)).thenReturn(response);

        mockMvc.perform(get("/api/payments/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mpesaRef").value("TXN001"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void stkPush_withValidRequest_returns202WithCheckoutId() throws Exception {
        StkPushInitiateResponse stkResponse = StkPushInitiateResponse.builder()
                .checkoutRequestId("ws_CO_123")
                .message("STK push sent. Awaiting parent confirmation.")
                .build();
        when(stkPushService.initiate(any())).thenReturn(stkResponse);

        StkPushRequest req = new StkPushRequest();
        req.setParentId(UUID.randomUUID());
        req.setAmount(new BigDecimal("500"));
        req.setAccountReference("TEST");
        req.setDescription("Test payment");

        mockMvc.perform(post("/api/payments/stk-push")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.checkoutRequestId").value("ws_CO_123"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void stkPush_withMissingParentId_returns400() throws Exception {
        StkPushRequest req = new StkPushRequest();
        req.setAmount(new BigDecimal("500"));
        req.setAccountReference("TEST");
        req.setDescription("desc");

        mockMvc.perform(post("/api/payments/stk-push")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    private PaymentResponse paymentResponse() {
        return PaymentResponse.builder()
                .id(UUID.randomUUID())
                .mpesaRef("TXN001")
                .phoneNumber("254712345678")
                .amount(new BigDecimal("500.00"))
                .status("ALLOCATED")
                .source("C2B")
                .build();
    }
}
