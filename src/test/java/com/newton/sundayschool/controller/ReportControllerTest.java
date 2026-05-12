package com.newton.sundayschool.controller;

import com.newton.sundayschool.config.SecurityConfig;
import com.newton.sundayschool.dto.response.*;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.security.AdminUserDetailsService;
import com.newton.sundayschool.security.JwtTokenProvider;
import com.newton.sundayschool.service.ReportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReportController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class ReportControllerTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean ReportService reportService;
    @MockitoBean JwtTokenProvider tokenProvider;
    @MockitoBean AdminUserDetailsService userDetailsService;

    @Test
    void summary_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/reports/summary"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void summary_authenticated_returnsNetBalance() throws Exception {
        SummaryReportResponse response = SummaryReportResponse.builder()
                .totalContributions(new BigDecimal("10000.00"))
                .totalExpenses(new BigDecimal("3000.00"))
                .netBalance(new BigDecimal("7000.00"))
                .birthdayFundBalance(new BigDecimal("1000.00"))
                .period(SummaryReportResponse.Period.builder()
                        .from(LocalDate.of(2000, 1, 1))
                        .to(LocalDate.now())
                        .build())
                .build();
        when(reportService.getSummary()).thenReturn(response);

        mockMvc.perform(get("/api/reports/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.netBalance").value(7000.00))
                .andExpect(jsonPath("$.totalContributions").value(10000.00))
                .andExpect(jsonPath("$.totalExpenses").value(3000.00));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void monthly_withDefaultYear_usesCurrentYear() throws Exception {
        MonthlyReportResponse response = MonthlyReportResponse.builder()
                .year(2025)
                .months(List.of())
                .build();
        when(reportService.getMonthly(anyInt())).thenReturn(response);

        mockMvc.perform(get("/api/reports/monthly"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.year").value(2025))
                .andExpect(jsonPath("$.months").isArray());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void monthly_withExplicitYear_passesYearToService() throws Exception {
        MonthlyReportResponse response = MonthlyReportResponse.builder()
                .year(2024)
                .months(List.of())
                .build();
        when(reportService.getMonthly(2024)).thenReturn(response);

        mockMvc.perform(get("/api/reports/monthly").param("year", "2024"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.year").value(2024));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void childReport_withValidId_returns200() throws Exception {
        UUID childId = UUID.randomUUID();
        ChildReportResponse response = ChildReportResponse.builder()
                .childId(childId)
                .childName("Grace Wambui")
                .totalAllocated(new BigDecimal("500.00"))
                .allocations(List.of())
                .build();
        when(reportService.getChildReport(childId)).thenReturn(response);

        mockMvc.perform(get("/api/reports/child/{id}", childId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.childName").value("Grace Wambui"))
                .andExpect(jsonPath("$.totalAllocated").value(500.00));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void childReport_withUnknownId_returns404() throws Exception {
        UUID childId = UUID.randomUUID();
        when(reportService.getChildReport(childId))
                .thenThrow(new ResourceNotFoundException("Child not found"));

        mockMvc.perform(get("/api/reports/child/{id}", childId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Child not found"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void parentReport_withValidId_returns200() throws Exception {
        UUID parentId = UUID.randomUUID();
        ParentReportResponse response = ParentReportResponse.builder()
                .parentId(parentId)
                .parentName("Joyce Muthoni")
                .phoneNumber("254712000001")
                .totalPaid(new BigDecimal("1000.00"))
                .payments(List.of())
                .build();
        when(reportService.getParentReport(parentId)).thenReturn(response);

        mockMvc.perform(get("/api/reports/parent/{id}", parentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parentName").value("Joyce Muthoni"))
                .andExpect(jsonPath("$.totalPaid").value(1000.00));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void parentReport_withUnknownId_returns404() throws Exception {
        UUID parentId = UUID.randomUUID();
        when(reportService.getParentReport(parentId))
                .thenThrow(new ResourceNotFoundException("Parent not found"));

        mockMvc.perform(get("/api/reports/parent/{id}", parentId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Parent not found"));
    }
}
