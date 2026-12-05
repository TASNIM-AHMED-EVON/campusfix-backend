package com.campusfix.controller;

import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.exception.ResourceInUseException;
import com.campusfix.exception.DuplicateResourceException;
import org.springframework.http.MediaType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.campusfix.config.SecurityConfig;
import com.campusfix.dto.CategoryResponse;
import com.campusfix.exception.GlobalExceptionHandler;
import com.campusfix.security.JwtAuthenticationFilter;
import com.campusfix.security.JwtService;
import com.campusfix.service.CategoryService;

@WebMvcTest(CategoryController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class CategoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CategoryService categoryService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    void listingCategoriesWithoutATokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/categories"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void aLoggedInUserSeesTheActiveCategories() throws Exception {
        when(categoryService.getActiveCategories()).thenReturn(List.of(
                new CategoryResponse(1L, "ELECTRICAL", "Lights and outlets"),
                new CategoryResponse(3L, "NETWORK", "Wi-Fi and LAN")));

        mockMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("ELECTRICAL"))
                .andExpect(jsonPath("$[1].name").value("NETWORK"));
    }

    private static final String BODY = """
            {"name":"HVAC","description":"Air conditioning","active":true}
            """;

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminSeesInactiveCategoriesToo() throws Exception {
        when(categoryService.getAllCategories()).thenReturn(List.of(
                new CategoryResponse(1L, "NETWORK", "Wi-Fi", true),
                new CategoryResponse(2L, "OLD", "Retired", false)));

        mockMvc.perform(get("/api/categories/all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].active").value(false));
    }

    @Test
    @WithMockUser(roles = "USER")
    void aNormalUserCannotListAllCategories() throws Exception {
        mockMvc.perform(get("/api/categories/all")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "USER")
    void aLoggedInUserCanReadOneCategory() throws Exception {
        when(categoryService.getById(1L)).thenReturn(new CategoryResponse(1L, "NETWORK", "Wi-Fi"));

        mockMvc.perform(get("/api/categories/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("NETWORK"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void readingAnUnknownCategoryIsNotFound() throws Exception {
        when(categoryService.getById(9L)).thenThrow(new ResourceNotFoundException("Category not found: 9"));

        mockMvc.perform(get("/api/categories/9")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCanCreateACategory() throws Exception {
        when(categoryService.create(any())).thenReturn(new CategoryResponse(5L, "HVAC", "Air conditioning", true));

        mockMvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("HVAC"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void aCategoryWithoutANameIsRejected() throws Exception {
        mockMvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"x\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(categoryService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void creatingADuplicateCategoryIsAConflict() throws Exception {
        when(categoryService.create(any())).thenThrow(new DuplicateResourceException("Category already exists: HVAC"));

        mockMvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles = "MAINTENANCE")
    void staffCannotCreateUpdateOrDeleteCategories() throws Exception {
        mockMvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/categories/1").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/categories/1")).andExpect(status().isForbidden());

        verifyNoInteractions(categoryService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCanUpdateACategory() throws Exception {
        when(categoryService.update(eq(1L), any())).thenReturn(new CategoryResponse(1L, "HVAC", "Air conditioning", true));

        mockMvc.perform(put("/api/categories/1").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("HVAC"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCanDeleteACategory() throws Exception {
        mockMvc.perform(delete("/api/categories/1")).andExpect(status().isNoContent());

        verify(categoryService).delete(1L);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void deletingACategoryThatIsInUseIsAConflict() throws Exception {
        doThrow(new ResourceInUseException("in use")).when(categoryService).delete(1L);

        mockMvc.perform(delete("/api/categories/1")).andExpect(status().isConflict());
    }
}
