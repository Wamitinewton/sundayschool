package com.newton.sundayschool.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.newton.sundayschool.config.SecurityConfig;
import com.newton.sundayschool.dto.request.CreateChildRequest;
import com.newton.sundayschool.dto.request.UpdateChildRequest;
import com.newton.sundayschool.dto.response.ChildResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.security.AdminUserDetailsService;
import com.newton.sundayschool.security.JwtTokenProvider;
import com.newton.sundayschool.service.ChildService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChildController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class ChildControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    @MockitoBean ChildService childService;
    @MockitoBean JwtTokenProvider tokenProvider;
    @MockitoBean AdminUserDetailsService userDetailsService;

    @Test
    void list_withoutBearerToken_returns401() throws Exception {
        mockMvc.perform(get("/api/children"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void list_withValidToken_returns200WithPageStructure() throws Exception {
        when(childService.listChildren(any(), anyInt(), anyInt(), any()))
                .thenReturn(emptyPage());

        mockMvc.perform(get("/api/children"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void list_withSearchParam_passesSearchToService() throws Exception {
        when(childService.listChildren(eq("Amara"), anyInt(), anyInt(), any()))
                .thenReturn(emptyPage());

        mockMvc.perform(get("/api/children").param("search", "Amara"))
                .andExpect(status().isOk());

        verify(childService).listChildren(eq("Amara"), anyInt(), anyInt(), any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getById_withValidId_returns200() throws Exception {
        UUID id = UUID.randomUUID();
        ChildResponse response = childResponse(id, "John", "Doe");
        when(childService.getChild(id)).thenReturn(response);

        mockMvc.perform(get("/api/children/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("John"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_withValidBody_returns201() throws Exception {
        CreateChildRequest req = validCreateRequest();
        ChildResponse response = childResponse(UUID.randomUUID(), "John", "Doe");
        when(childService.createChild(any())).thenReturn(response);

        mockMvc.perform(post("/api/children")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.firstName").value("John"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_withMissingFirstName_returns400() throws Exception {
        CreateChildRequest req = validCreateRequest();
        req.setFirstName("");

        mockMvc.perform(post("/api/children")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_withFutureDateOfBirth_returns400() throws Exception {
        CreateChildRequest req = validCreateRequest();
        req.setDateOfBirth(LocalDate.now().plusYears(1));

        mockMvc.perform(post("/api/children")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_withPartialBody_returns200() throws Exception {
        UUID id = UUID.randomUUID();
        UpdateChildRequest req = new UpdateChildRequest();
        req.setFirstName("UpdatedName");
        when(childService.updateChild(eq(id), any())).thenReturn(childResponse(id, "UpdatedName", "Doe"));

        mockMvc.perform(put("/api/children/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("UpdatedName"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_withValidId_returns204() throws Exception {
        UUID id = UUID.randomUUID();
        doNothing().when(childService).deleteChild(id);

        mockMvc.perform(delete("/api/children/{id}", id))
                .andExpect(status().isNoContent());
    }

    private PageResponse<ChildResponse> emptyPage() {
        return PageResponse.<ChildResponse>builder()
                .content(List.of())
                .totalElements(0)
                .totalPages(0)
                .page(0)
                .size(20)
                .build();
    }

    private ChildResponse childResponse(UUID id, String firstName, String lastName) {
        return ChildResponse.builder()
                .id(id)
                .firstName(firstName)
                .lastName(lastName)
                .dateOfBirth(LocalDate.of(2015, 6, 15))
                .age(9)
                .build();
    }

    private CreateChildRequest validCreateRequest() {
        CreateChildRequest req = new CreateChildRequest();
        req.setFirstName("John");
        req.setLastName("Doe");
        req.setDateOfBirth(LocalDate.of(2015, 6, 15));
        req.setParentName("Jane Doe");
        req.setParentPhone("0712345678");
        return req;
    }
}
