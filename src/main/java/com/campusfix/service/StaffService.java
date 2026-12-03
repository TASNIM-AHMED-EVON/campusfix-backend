package com.campusfix.service;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusfix.dto.RegisterRequest;
import com.campusfix.dto.StaffResponse;
import com.campusfix.dto.UserResponse;
import com.campusfix.entity.Role;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.exception.DuplicateEmailException;
import com.campusfix.repository.RoleRepository;
import com.campusfix.repository.ServiceRequestRepository;
import com.campusfix.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/** Admin tools for maintenance personnel: list them with their workload and create their accounts. */
@Service
@RequiredArgsConstructor
public class StaffService {

    private static final Set<RequestStatus> OPEN_STATUSES = EnumSet.of(RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final ServiceRequestRepository requestRepository;

    @Transactional(readOnly = true)
    public List<StaffResponse> listActiveStaff() {
        return userRepository.findByRoleNameAndActiveTrue(RoleName.MAINTENANCE).stream()
                .map(staff -> StaffResponse.from(staff, openRequestCount(staff.getId())))
                .toList();
    }

    /** Only admins create maintenance accounts; public registration always produces a plain USER. */
    @Transactional
    public UserResponse createStaff(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateEmailException(email);
        }

        Role role = roleRepository.findByName(RoleName.MAINTENANCE)
                .orElseThrow(() -> new IllegalStateException("Role MAINTENANCE is missing; check the database migrations"));

        User staff = User.builder()
                .name(request.name().trim())
                .email(email)
                .password(passwordEncoder.encode(request.password()))
                .phone(request.phone())
                .role(role)
                .build();
        return UserResponse.from(userRepository.save(staff));
    }

    private long openRequestCount(Long staffId) {
        return requestRepository.findByAssignedStaffIdOrderByCreatedAtDesc(staffId).stream()
                .filter(request -> OPEN_STATUSES.contains(request.getStatus()))
                .count();
    }
}
