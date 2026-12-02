package com.campusfix.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.campusfix.config.FailoverDataSource;
import com.campusfix.config.SecurityConfig;
import com.campusfix.dto.DatabaseStatusResponse;
import com.campusfix.exception.GlobalExceptionHandler;
import com.campusfix.security.JwtAuthenticationFilter;
import com.campusfix.security.JwtService;

@WebMvcTest(DatabaseStatusController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class})
class DatabaseStatusControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FailoverDataSource dataSource;
    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private UserDetailsService userDetailsService;

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminSeesThePrimaryWhileItIsInUse() throws Exception {
        when(dataSource.isUsingStandby()).thenReturn(false);

        mockMvc.perform(get("/api/admin/database"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDatabase").value("primary"))
                .andExpect(jsonPath("$.failoverEnabled").value(true));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void anAdminSeesWhenTheApplicationHasFailedOver() throws Exception {
        when(dataSource.isUsingStandby()).thenReturn(true);

        mockMvc.perform(get("/api/admin/database"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeDatabase").value("standby"));
    }

    @Test
    @WithMockUser(roles = "USER")
    void aNormalUserCannotSeeTheDatabaseStatus() throws Exception {
        mockMvc.perform(get("/api/admin/database"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MAINTENANCE")
    void maintenanceStaffCannotSeeTheDatabaseStatus() throws Exception {
        mockMvc.perform(get("/api/admin/database"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousUsersAreUnauthorized() throws Exception {
        mockMvc.perform(get("/api/admin/database"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void withoutAStandbyTheStatusSaysFailoverIsDisabled() {
        DatabaseStatusController controller = new DatabaseStatusController(mock(DataSource.class));

        assertThat(controller.status()).isEqualTo(new DatabaseStatusResponse("primary", false));
    }
}
