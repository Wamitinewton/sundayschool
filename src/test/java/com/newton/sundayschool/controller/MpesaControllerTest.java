package com.newton.sundayschool.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.newton.sundayschool.config.MpesaConfig;
import com.newton.sundayschool.config.SecurityConfig;
import com.newton.sundayschool.dto.request.MpesaC2bRequest;
import com.newton.sundayschool.security.AdminUserDetailsService;
import com.newton.sundayschool.security.JwtTokenProvider;
import com.newton.sundayschool.service.DarajaTokenService;
import com.newton.sundayschool.service.MpesaCallbackService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.reactive.function.client.WebClient;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MpesaController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class MpesaControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    @MockitoBean MpesaCallbackService callbackService;
    @MockitoBean DarajaTokenService darajaTokenService;
    @MockitoBean MpesaConfig mpesaConfig;
    @MockitoBean WebClient.Builder webClientBuilder;
    @MockitoBean JwtTokenProvider tokenProvider;
    @MockitoBean AdminUserDetailsService userDetailsService;

    @Test
    void validate_withAnyBody_returns200Accepted() throws Exception {
        mockMvc.perform(post("/api/mpesa/c2b/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(c2bRequest("TXN001"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ResultCode").value("0"))
                .andExpect(jsonPath("$.ResultDesc").value("Accepted"));
    }

    @Test
    void confirm_happyPath_returns200Success() throws Exception {
        mockMvc.perform(post("/api/mpesa/c2b/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(c2bRequest("TXN002"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ResultCode").value("00000000"))
                .andExpect(jsonPath("$.ResultDesc").value("Success"));

        verify(callbackService).handleC2bConfirmation(any());
    }

    @Test
    void confirm_whenServiceThrows_stillReturns200() throws Exception {
        doThrow(new RuntimeException("DB error")).when(callbackService).handleC2bConfirmation(any());

        mockMvc.perform(post("/api/mpesa/c2b/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(c2bRequest("TXN003"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ResultCode").value("00000000"));
    }

    private MpesaC2bRequest c2bRequest(String transId) {
        MpesaC2bRequest req = new MpesaC2bRequest();
        req.setTransId(transId);
        req.setTransAmount("500.00");
        req.setMsisdn("254712345678");
        req.setBillRefNumber("TEST");
        req.setTransTime("20240101120000");
        return req;
    }
}
