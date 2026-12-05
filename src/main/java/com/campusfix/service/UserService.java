package com.campusfix.service;

import java.util.List;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusfix.dto.CreateUserRequest;
import com.campusfix.dto.UpdateUserRequest;
import com.campusfix.dto.UserResponse;
import com.campusfix.entity.Role;
import com.campusfix.entity.User;
import com.campusfix.enums.RoleName;
import com.campusfix.exception.DuplicateEmailException;
import com.campusfix.exception.InvalidRequestException;
import com.campusfix.exception.ResourceInUseException;
import com.campusfix.exception.UserNotFoundException;
import com.campusfix.repository.RoleRepository;
import com.campusfix.repository.UserRepository;

import lombok.RequiredArgsConstructor;

/** Profile lookups for everyone, and account management (create, update, delete) for administrators. */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public UserResponse getByEmail(String email) {
        return userRepository.findByEmail(email)
                .map(UserResponse::from)
                .orElseThrow(() -> new UserNotFoundException(email));
    }

    @Transactional(readOnly = true)
    public List<UserResponse> getAll() {
        return userRepository.findAll().stream()
                .map(UserResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public UserResponse getById(Long id) {
        return UserResponse.from(find(id));
    }

    @Transactional
    public UserResponse create(CreateUserRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateEmailException(email);
        }

        User user = User.builder()
                .name(request.name().trim())
                .email(email)
                .password(passwordEncoder.encode(request.password()))
                .phone(request.phone())
                .role(findRole(request.role()))
                .build();
        return UserResponse.from(userRepository.save(user));
    }

    /** Changes name, phone, role and active flag. Admins cannot lock themselves out by changing their own role or status. */
    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request, String adminEmail) {
        User user = find(id);
        User admin = findByEmail(adminEmail);

        boolean isSelf = admin.getId().equals(user.getId());
        boolean changesRole = user.getRole().getName() != request.role();
        if (isSelf && (changesRole || !request.active())) {
            throw new InvalidRequestException("You cannot change your own role or deactivate your own account");
        }

        user.setName(request.name().trim());
        user.setPhone(request.phone());
        user.setActive(request.active());
        if (changesRole) {
            user.setRole(findRole(request.role()));
            if (request.role() != RoleName.MAINTENANCE) {
                // Specialties only make sense for maintenance staff
                user.getSpecialties().clear();
            }
        }
        return UserResponse.from(userRepository.save(user));
    }

    /** A user who already has requests, assignments or notifications cannot be deleted; deactivate the account instead. */
    @Transactional
    public void delete(Long id, String adminEmail) {
        User user = find(id);
        User admin = findByEmail(adminEmail);
        if (admin.getId().equals(user.getId())) {
            throw new InvalidRequestException("You cannot delete your own account");
        }

        try {
            userRepository.delete(user);
            userRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ResourceInUseException(
                    "User " + user.getEmail() + " has request history and cannot be deleted. Deactivate the account instead.");
        }
    }

    private User find(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException(String.valueOf(id)));
    }

    private User findByEmail(String email) {
        return userRepository.findByEmail(email).orElseThrow(() -> new UserNotFoundException(email));
    }

    private Role findRole(RoleName name) {
        return roleRepository.findByName(name)
                .orElseThrow(() -> new IllegalStateException("Role " + name + " is missing; check the database migrations"));
    }
}
