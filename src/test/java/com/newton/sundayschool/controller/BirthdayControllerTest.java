package com.newton.sundayschool.controller;

import com.newton.sundayschool.config.SecurityConfig;
import com.newton.sundayschool.dto.response.BirthdayFundResponse;
import com.newton.sundayschool.dto.response.BirthdayResponse;
import com.newton.sundayschool.security.AdminUserDetailsService;
import com.newton.sundayschool.security.JwtTokenProvider;
import com.newton.sundayschool.service.BirthdayService;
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
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BirthdayController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class BirthdayControllerTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean BirthdayService birthdayService;
    @MockitoBean JwtTokenProvider tokenProvider;
    @MockitoBean AdminUserDetailsService userDetailsService;

    @Test
    void getBirthdays_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/birthdays"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getBirthdays_withMatchingChildren_returnsList() throws Exception {
        BirthdayResponse.BirthdayChild child = BirthdayResponse.BirthdayChild.builder()
                .id(UUID.randomUUID())
                .name("Grace Wambui")
                .birthDate(LocalDate.now().withDayOfMonth(1))
                .age(9)
                .daysUntil(0L)
                .build();
        BirthdayResponse response = BirthdayResponse.builder()
                .month("2025-05")
                .birthdays(List.of(child))
                .build();
        when(birthdayService.getBirthdaysThisMonth()).thenReturn(response);

        mockMvc.perform(get("/api/birthdays"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2025-05"))
                .andExpect(jsonPath("$.birthdays[0].name").value("Grace Wambui"))
                .andExpect(jsonPath("$.birthdays[0].daysUntil").value(0));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getBirthdays_withNoChildren_returnsEmptyArray() throws Exception {
        BirthdayResponse response = BirthdayResponse.builder()
                .month("2025-05")
                .birthdays(List.of())
                .build();
        when(birthdayService.getBirthdaysThisMonth()).thenReturn(response);

        mockMvc.perform(get("/api/birthdays"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.birthdays").isEmpty());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getFund_withBalance_returnsBalanceAndDeposits() throws Exception {
        BirthdayFundResponse.RecentDeposit deposit = BirthdayFundResponse.RecentDeposit.builder()
                .id(UUID.randomUUID())
                .amount(new BigDecimal("500.00"))
                .receivedAt(OffsetDateTime.now())
                .build();
        BirthdayFundResponse response = BirthdayFundResponse.builder()
                .balance(new BigDecimal("1500.00"))
                .recentDeposits(List.of(deposit))
                .build();
        when(birthdayService.getBirthdayFund()).thenReturn(response);

        mockMvc.perform(get("/api/birthdays/fund"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(1500.00))
                .andExpect(jsonPath("$.recentDeposits[0].amount").value(500.00));
    }

    @Test
    void getFund_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/birthdays/fund"))
                .andExpect(status().isUnauthorized());
    }
}
