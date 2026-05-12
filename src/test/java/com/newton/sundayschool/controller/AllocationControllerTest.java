package com.newton.sundayschool.controller;

import com.newton.sundayschool.config.SecurityConfig;
import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.security.AdminUserDetailsService;
import com.newton.sundayschool.security.JwtTokenProvider;
import com.newton.sundayschool.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AllocationController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class AllocationControllerTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean PaymentService paymentService;
    @MockitoBean JwtTokenProvider tokenProvider;
    @MockitoBean AdminUserDetailsService userDetailsService;

    @Test
    @WithMockUser(roles = "ADMIN")
    void byPayment_withValidId_returnsAllocationResponse() throws Exception {
        UUID paymentId = UUID.randomUUID();
        AllocationResponse response = AllocationResponse.builder()
                .paymentId(paymentId)
                .mpesaRef("TXN001")
                .totalAmount(new BigDecimal("500.00"))
                .allocations(List.of())
                .build();

        when(paymentService.getPaymentWithAllocations(paymentId)).thenReturn(response);

        mockMvc.perform(get("/api/allocations/payment/" + paymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mpesaRef").value("TXN001"))
                .andExpect(jsonPath("$.totalAmount").value(500.00));
    }

    @Test
    void byPayment_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/allocations/payment/" + UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }
}
