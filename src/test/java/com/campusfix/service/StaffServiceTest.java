package com.campusfix.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.campusfix.dto.RegisterRequest;
import com.campusfix.dto.StaffResponse;
import com.campusfix.dto.UserResponse;
import com.campusfix.entity.Role;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.exception.DuplicateEmailException;
import com.campusfix.repository.RoleRepository;
import com.campusfix.repository.ServiceRequestRepository;
import com.campusfix.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StaffServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private ServiceRequestRepository requestRepository;

    @InjectMocks
    private StaffService service;

    private final Role maintenanceRole = Role.builder().id(2L).name(RoleName.MAINTENANCE).build();

    private RegisterRequest newStaff(String email) {
        return new RegisterRequest("Rafi Hasan", email, "secret123", "01800000000");
    }

    private void stubSuccessfulCreation() {
        when(userRepository.existsByEmail("rafi@campus.edu")).thenReturn(false);
        when(roleRepository.findByName(RoleName.MAINTENANCE)).thenReturn(Optional.of(maintenanceRole));
        when(passwordEncoder.encode("secret123")).thenReturn("HASHED");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createStaffEncodesThePasswordAndAssignsTheMaintenanceRole() {
        stubSuccessfulCreation();

        UserResponse response = service.createStaff(newStaff("rafi@campus.edu"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getPassword()).isEqualTo("HASHED");
        assertThat(response.role()).isEqualTo("MAINTENANCE");
    }

    @Test
    void createStaffNormalizesTheEmail() {
        stubSuccessfulCreation();

        UserResponse response = service.createStaff(newStaff("  Rafi@Campus.EDU "));

        assertThat(response.email()).isEqualTo("rafi@campus.edu");
    }

    @Test
    void createStaffRejectsAnEmailThatIsAlreadyUsed() {
        when(userRepository.existsByEmail("rafi@campus.edu")).thenReturn(true);

        assertThatThrownBy(() -> service.createStaff(newStaff("rafi@campus.edu")))
                .isInstanceOf(DuplicateEmailException.class);

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void createStaffFailsClearlyWhenTheMaintenanceRoleIsMissing() {
        when(userRepository.existsByEmail("rafi@campus.edu")).thenReturn(false);
        when(roleRepository.findByName(RoleName.MAINTENANCE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createStaff(newStaff("rafi@campus.edu")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void listShowsHowManyOpenRequestsEachStaffMemberHas() {
        User busy = User.builder().id(7L).name("Busy").email("busy@campus.edu").password("H").role(maintenanceRole).build();
        User free = User.builder().id(8L).name("Free").email("free@campus.edu").password("H").role(maintenanceRole).build();
        when(userRepository.findByRoleNameAndActiveTrue(RoleName.MAINTENANCE)).thenReturn(List.of(busy, free));
        when(requestRepository.findByAssignedStaffIdOrderByCreatedAtDesc(7L)).thenReturn(List.of(
                ServiceRequest.builder().status(RequestStatus.ASSIGNED).build(),
                ServiceRequest.builder().status(RequestStatus.IN_PROGRESS).build(),
                ServiceRequest.builder().status(RequestStatus.CLOSED).build()));
        when(requestRepository.findByAssignedStaffIdOrderByCreatedAtDesc(8L)).thenReturn(List.of());

        List<StaffResponse> result = service.listActiveStaff();

        assertThat(result).extracting(StaffResponse::openRequests).containsExactly(2L, 0L);
        assertThat(result).extracting(StaffResponse::name).containsExactly("Busy", "Free");
    }
}
