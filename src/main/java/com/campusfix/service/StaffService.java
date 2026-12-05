package com.campusfix.service;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusfix.dto.CategoryResponse;
import com.campusfix.dto.RegisterRequest;
import com.campusfix.dto.StaffResponse;
import com.campusfix.dto.UserResponse;
import com.campusfix.entity.Category;
import com.campusfix.entity.Role;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.exception.DuplicateEmailException;
import com.campusfix.exception.InvalidRequestException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.repository.CategoryRepository;
import com.campusfix.repository.RoleRepository;
import com.campusfix.repository.ServiceRequestRepository;
import com.campusfix.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/** Admin tools for maintenance personnel: list them with their workload, create their accounts and manage their specialties. */
@Service
@RequiredArgsConstructor
public class StaffService {

    private static final Set<RequestStatus> OPEN_STATUSES = EnumSet.of(RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final ServiceRequestRepository requestRepository;
    private final CategoryRepository categoryRepository;

    /** Lists active staff. When a category is given, only the staff who specialise in it are returned. */
    @Transactional(readOnly = true)
    public List<StaffResponse> listActiveStaff(Long categoryId) {
        return userRepository.findByRoleNameAndActiveTrue(RoleName.MAINTENANCE).stream()
                .filter(staff -> categoryId == null || hasSpecialty(staff, categoryId))
                .map(staff -> StaffResponse.from(staff, openRequestCount(staff.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> getSpecialties(Long staffId) {
        return findStaff(staffId).getSpecialties().stream()
                .map(CategoryResponse::from)
                .sorted(Comparator.comparing(CategoryResponse::name))
                .toList();
    }

    /** Replaces the staff member's specialties with exactly the given categories (an empty set clears them). */
    @Transactional
    public StaffResponse replaceSpecialties(Long staffId, Set<Long> categoryIds) {
        User staff = findStaff(staffId);

        Set<Long> wanted = new HashSet<>(categoryIds);
        List<Category> categories = categoryRepository.findAllById(wanted);
        if (categories.size() != wanted.size()) {
            Set<Long> missing = new HashSet<>(wanted);
            categories.forEach(category -> missing.remove(category.getId()));
            throw new ResourceNotFoundException("Category not found: " + missing);
        }

        staff.getSpecialties().clear();
        staff.getSpecialties().addAll(categories);
        return StaffResponse.from(userRepository.save(staff), openRequestCount(staffId));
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

    private User findStaff(Long staffId) {
        User staff = userRepository.findById(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff member not found: " + staffId));
        if (staff.getRole().getName() != RoleName.MAINTENANCE) {
            throw new InvalidRequestException("User " + staffId + " is not a maintenance staff member");
        }
        return staff;
    }

    private boolean hasSpecialty(User staff, Long categoryId) {
        return staff.getSpecialties().stream().anyMatch(category -> category.getId().equals(categoryId));
    }

    private long openRequestCount(Long staffId) {
        return requestRepository.findByAssignedStaffIdOrderByCreatedAtDesc(staffId).stream()
                .filter(request -> OPEN_STATUSES.contains(request.getStatus()))
                .count();
    }
}
