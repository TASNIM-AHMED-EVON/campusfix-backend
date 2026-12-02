package com.campusfix.dto;

import com.campusfix.entity.User;

/** A maintenance staff member with their current workload, shown to admins when assigning. */
public record StaffResponse(Long id, String name, String email, String phone, long openRequests) {

    public static StaffResponse from(User staff, long openRequests) {
        return new StaffResponse(staff.getId(), staff.getName(), staff.getEmail(), staff.getPhone(), openRequests);
    }
}
