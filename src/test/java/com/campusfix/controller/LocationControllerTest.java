package com.campusfix.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.campusfix.config.SecurityConfig;
import com.campusfix.dto.LocationResponse;
import com.campusfix.exception.DuplicateResourceException;
import com.campusfix.exception.GlobalExceptionHandler;
import com.campusfix.exception.ResourceInUseException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.security.JwtAuthenticationFilter;
import com.campusfix.security.JwtService;
import com.campusfix.service.LocationService;

@WebMvcTest(LocationController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class LocationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LocationService locationService;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserDetailsService userDetailsService;

    private static final String BODY = """
            {"building":"CSE Building","floor":"2","room":"Lab 2","description":"Networking lab"}
            """;

    private LocationResponse lab() {
        return new LocationResponse(1L, "CSE Building", "2", "Lab 2", "Networking lab");
    }

    @Test
    void listingLocationsWithoutATokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/locations")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void aLoggedInUserCanListAndReadLocations() throws Exception {
        when(locationService.getAll()).thenReturn(List.of(lab()));
        when(locationService.getById(1L)).thenReturn(lab());

        mockMvc.perform(get("/api/locations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].building").value("CSE Building"));
        mockMvc.perform(get("/api/locations/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.room").value("Lab 2"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void readingAnUnknownLocationIsNotFound() throws Exception {
        when(locationService.getById(9L)).thenThrow(new ResourceNotFoundException("Location not found: 9"));

        mockMvc.perform(get("/api/locations/9")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCanCreateALocation() throws Exception {
        when(locationService.create(any())).thenReturn(lab());

        mockMvc.perform(post("/api/locations").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void aLocationWithoutABuildingIsRejected() throws Exception {
        mockMvc.perform(post("/api/locations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"floor\":\"2\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(locationService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void creatingADuplicateLocationIsAConflict() throws Exception {
        when(locationService.create(any())).thenThrow(new DuplicateResourceException("This location already exists"));

        mockMvc.perform(post("/api/locations").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict());
    }

    @Test
    @WithMockUser(roles = "USER")
    void aNormalUserCannotCreateUpdateOrDeleteLocations() throws Exception {
        mockMvc.perform(post("/api/locations").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/locations/1").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/locations/1")).andExpect(status().isForbidden());

        verifyNoInteractions(locationService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCanUpdateALocation() throws Exception {
        when(locationService.update(org.mockito.ArgumentMatchers.eq(1L), any())).thenReturn(lab());

        mockMvc.perform(put("/api/locations/1").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.building").value("CSE Building"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminCanDeleteALocation() throws Exception {
        mockMvc.perform(delete("/api/locations/1")).andExpect(status().isNoContent());

        verify(locationService).delete(1L);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void deletingALocationThatIsInUseIsAConflict() throws Exception {
        org.mockito.Mockito.doThrow(new ResourceInUseException("in use")).when(locationService).delete(1L);

        mockMvc.perform(delete("/api/locations/1")).andExpect(status().isConflict());
    }
}
