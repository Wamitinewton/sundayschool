package com.newton.sundayschool.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.newton.sundayschool.config.SecurityConfig;
import com.newton.sundayschool.dto.request.ManualAllocationRequest;
import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.dto.response.TriagePaymentResponse;
import com.newton.sundayschool.security.AdminUserDetailsService;
import com.newton.sundayschool.security.JwtTokenProvider;
import com.newton.sundayschool.service.TriageService;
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
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TriageController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class TriageControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    @MockitoBean TriageService triageService;
    @MockitoBean JwtTokenProvider tokenProvider;
    @MockitoBean AdminUserDetailsService userDetailsService;

    @Test
    @WithMockUser(roles = "ADMIN")
    void list_authenticated_returnsUnallocatedPayments() throws Exception {
        TriagePaymentResponse triage = TriagePaymentResponse.builder()
                .id(UUID.randomUUID())
                .mpesaRef("TXN001")
                .phoneNumber("254712345678")
                .amount(new BigDecimal("500.00"))
                .flagReason("UNKNOWN_PHONE")
                .source("C2B")
                .receivedAt(OffsetDateTime.now())
                .build();

        when(triageService.listUnallocated()).thenReturn(List.of(triage));

        mockMvc.perform(get("/api/triage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].mpesaRef").value("TXN001"))
                .andExpect(jsonPath("$[0].flagReason").value("UNKNOWN_PHONE"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void resolve_withValidRequest_returns200AllocationResponse() throws Exception {
        UUID paymentId = UUID.randomUUID();
        AllocationResponse response = AllocationResponse.builder()
                .paymentId(paymentId)
                .mpesaRef("TXN001")
                .totalAmount(new BigDecimal("500.00"))
                .allocations(List.of())
                .build();

        when(triageService.resolve(any())).thenReturn(response);

        ManualAllocationRequest req = buildRequest(paymentId, UUID.randomUUID(), new BigDecimal("500.00"));

        mockMvc.perform(post("/api/triage/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mpesaRef").value("TXN001"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void resolve_withMissingPaymentId_returns400() throws Exception {
        ManualAllocationRequest req = new ManualAllocationRequest();
        // paymentId left null
        ManualAllocationRequest.AllocationItem item = new ManualAllocationRequest.AllocationItem();
        item.setChildId(UUID.randomUUID());
        item.setAmount(new BigDecimal("500.00"));
        req.setAllocations(List.of(item));

        mockMvc.perform(post("/api/triage/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void resolve_withEmptyAllocations_returns400() throws Exception {
        ManualAllocationRequest req = new ManualAllocationRequest();
        req.setPaymentId(UUID.randomUUID());
        req.setAllocations(List.of());

        mockMvc.perform(post("/api/triage/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void list_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/triage"))
                .andExpect(status().isUnauthorized());
    }

    private ManualAllocationRequest buildRequest(UUID paymentId, UUID childId, BigDecimal amount) {
        ManualAllocationRequest req = new ManualAllocationRequest();
        req.setPaymentId(paymentId);
        ManualAllocationRequest.AllocationItem item = new ManualAllocationRequest.AllocationItem();
        item.setChildId(childId);
        item.setAmount(amount);
        req.setAllocations(List.of(item));
        return req;
    }
}
