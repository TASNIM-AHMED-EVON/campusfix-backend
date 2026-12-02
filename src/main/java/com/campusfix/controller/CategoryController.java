package com.campusfix.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.campusfix.dto.CategoryResponse;
import com.campusfix.service.CategoryService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    /** Any logged-in user can list the active categories (used by the create-request form). */
    @GetMapping
    public List<CategoryResponse> list() {
        return categoryService.getActiveCategories();
    }
}
