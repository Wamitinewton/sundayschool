package com.newton.sundayschool.controller;

import com.newton.sundayschool.config.SecurityConfig;
import com.newton.sundayschool.dto.response.DashboardResponse;
import com.newton.sundayschool.security.AdminUserDetailsService;
import com.newton.sundayschool.security.JwtTokenProvider;
import com.newton.sundayschool.service.DashboardService;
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

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class DashboardControllerTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean DashboardService dashboardService;
    @MockitoBean JwtTokenProvider tokenProvider;
    @MockitoBean AdminUserDetailsService userDetailsService;

    @Test
    void getDashboard_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/dashboard"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getDashboard_authenticated_returnsNonNullFields() throws Exception {
        DashboardResponse response = DashboardResponse.builder()
                .totalGeneralContributions(new BigDecimal("15000.00"))
                .birthdayFundBalance(new BigDecimal("2500.00"))
                .pendingTriageCount(3L)
                .recentActivity(List.of())
                .build();
        when(dashboardService.getDashboard()).thenReturn(response);

        mockMvc.perform(get("/api/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalGeneralContributions").value(15000.00))
                .andExpect(jsonPath("$.birthdayFundBalance").value(2500.00))
                .andExpect(jsonPath("$.pendingTriageCount").value(3))
                .andExpect(jsonPath("$.recentActivity").isArray());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getDashboard_withZeroValues_returnsZeroNotNull() throws Exception {
        DashboardResponse response = DashboardResponse.builder()
                .totalGeneralContributions(BigDecimal.ZERO)
                .birthdayFundBalance(BigDecimal.ZERO)
                .pendingTriageCount(0L)
                .recentActivity(List.of())
                .build();
        when(dashboardService.getDashboard()).thenReturn(response);

        mockMvc.perform(get("/api/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalGeneralContributions").value(0))
                .andExpect(jsonPath("$.birthdayFundBalance").value(0))
                .andExpect(jsonPath("$.pendingTriageCount").value(0));
    }
}
