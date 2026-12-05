package com.campusfix.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.campusfix.dto.CategoryResponse;
import com.campusfix.dto.RegisterRequest;
import com.campusfix.dto.SpecialtiesRequest;
import com.campusfix.dto.StaffResponse;
import com.campusfix.dto.UserResponse;
import com.campusfix.service.StaffService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Everything under /api/staff is for administrators only. */
@RestController
@RequestMapping("/api/staff")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class StaffController {

    private final StaffService staffService;

    /** Active staff with their workload and specialties; "categoryId" keeps only the specialists for that category. */
    @GetMapping
    public List<StaffResponse> list(@RequestParam(required = false) Long categoryId) {
        return staffService.listActiveStaff(categoryId);
    }

    @GetMapping("/{id}/specialties")
    public List<CategoryResponse> specialties(@PathVariable Long id) {
        return staffService.getSpecialties(id);
    }

    @PutMapping("/{id}/specialties")
    public StaffResponse replaceSpecialties(@PathVariable Long id, @Valid @RequestBody SpecialtiesRequest request) {
        return staffService.replaceSpecialties(id, request.categoryIds());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@Valid @RequestBody RegisterRequest request) {
        return staffService.createStaff(request);
    }
}
