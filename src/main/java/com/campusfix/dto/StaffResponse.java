package com.campusfix.dto;

import java.util.Comparator;
import java.util.List;

import com.campusfix.entity.User;

/**
 * A maintenance staff member with their current workload and specialties, shown to admins when assigning.
 * Must be built inside a transaction because it reads the lazy specialties.
 */
public record StaffResponse(Long id, String name, String email, String phone, long openRequests,
        List<CategoryResponse> specialties) {

    public StaffResponse(Long id, String name, String email, String phone, long openRequests) {
        this(id, name, email, phone, openRequests, List.of());
    }

    public static StaffResponse from(User staff, long openRequests) {
        List<CategoryResponse> specialties = staff.getSpecialties().stream()
                .map(CategoryResponse::from)
                .sorted(Comparator.comparing(CategoryResponse::name))
                .toList();
        return new StaffResponse(staff.getId(), staff.getName(), staff.getEmail(), staff.getPhone(),
                openRequests, specialties);
    }
}
