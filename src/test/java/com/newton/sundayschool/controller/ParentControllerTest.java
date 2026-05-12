package com.newton.sundayschool.controller;

import com.newton.sundayschool.config.SecurityConfig;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.dto.response.ParentResponse;
import com.newton.sundayschool.security.AdminUserDetailsService;
import com.newton.sundayschool.security.JwtTokenProvider;
import com.newton.sundayschool.service.ParentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ParentController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class ParentControllerTest {

    @Autowired MockMvc mockMvc;

    @MockitoBean ParentService parentService;
    @MockitoBean JwtTokenProvider tokenProvider;
    @MockitoBean AdminUserDetailsService userDetailsService;

    @Test
    void list_withoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/parents"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void list_withValidToken_returns200WithPageStructure() throws Exception {
        when(parentService.listParents(any(), anyInt(), anyInt()))
                .thenReturn(emptyPage());

        mockMvc.perform(get("/api/parents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getById_withValidId_returns200() throws Exception {
        UUID id = UUID.randomUUID();
        when(parentService.getParent(id)).thenReturn(parentResponse(id));

        mockMvc.perform(get("/api/parents/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Jane Doe"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_withNameParam_returns200() throws Exception {
        UUID id = UUID.randomUUID();
        when(parentService.updateParent(eq(id), eq("New Name"), isNull()))
                .thenReturn(parentResponse(id));

        mockMvc.perform(put("/api/parents/{id}", id).param("name", "New Name"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_withNoParams_returns200() throws Exception {
        UUID id = UUID.randomUUID();
        when(parentService.updateParent(eq(id), isNull(), isNull()))
                .thenReturn(parentResponse(id));

        mockMvc.perform(put("/api/parents/{id}", id))
                .andExpect(status().isOk());
    }

    private PageResponse<ParentResponse> emptyPage() {
        return PageResponse.<ParentResponse>builder()
                .content(List.of())
                .totalElements(0)
                .totalPages(0)
                .page(0)
                .size(20)
                .build();
    }

    private ParentResponse parentResponse(UUID id) {
        return ParentResponse.builder()
                .id(id)
                .name("Jane Doe")
                .phoneNumber("254712345678")
                .totalContributions(BigDecimal.ZERO)
                .children(List.of())
                .build();
    }
}
