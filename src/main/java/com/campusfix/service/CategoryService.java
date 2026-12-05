package com.campusfix.service;

import java.util.List;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusfix.dto.CategoryRequest;
import com.campusfix.dto.CategoryResponse;
import com.campusfix.entity.Category;
import com.campusfix.exception.DuplicateResourceException;
import com.campusfix.exception.ResourceInUseException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.repository.CategoryRepository;

import lombok.RequiredArgsConstructor;

/** Read for everyone; create, update and delete are admin-only (enforced in the controller). */
@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;

    @Transactional(readOnly = true)
    public List<CategoryResponse> getActiveCategories() {
        return categoryRepository.findByActiveTrue().stream()
                .map(CategoryResponse::from)
                .toList();
    }

    /** Active and inactive categories, for the admin management screen. */
    @Transactional(readOnly = true)
    public List<CategoryResponse> getAllCategories() {
        return categoryRepository.findAll(Sort.by("name")).stream()
                .map(CategoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponse getById(Long id) {
        return CategoryResponse.from(find(id));
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        String name = normalizeName(request.name());
        if (categoryRepository.existsByName(name)) {
            throw new DuplicateResourceException("Category already exists: " + name);
        }

        Category category = Category.builder()
                .name(name)
                .description(cleanDescription(request.description()))
                .active(request.active() == null || request.active())
                .build();
        return CategoryResponse.from(categoryRepository.save(category));
    }

    @Transactional
    public CategoryResponse update(Long id, CategoryRequest request) {
        Category category = find(id);
        String name = normalizeName(request.name());
        if (categoryRepository.existsByNameAndIdNot(name, id)) {
            throw new DuplicateResourceException("Category already exists: " + name);
        }

        category.setName(name);
        category.setDescription(cleanDescription(request.description()));
        if (request.active() != null) {
            category.setActive(request.active());
        }
        return CategoryResponse.from(categoryRepository.save(category));
    }

    /** A category that requests still use cannot be deleted; deactivate it instead (update with active=false). */
    @Transactional
    public void delete(Long id) {
        Category category = find(id);
        try {
            categoryRepository.delete(category);
            categoryRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ResourceInUseException(
                    "Category " + category.getName() + " is used by existing requests. Deactivate it instead of deleting it.");
        }
    }

    private Category find(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + id));
    }

    /** Category names are stored in upper case, because the per-category rules match on the upper-case name. */
    private String normalizeName(String name) {
        return name.trim().toUpperCase(Locale.ROOT);
    }

    private String cleanDescription(String description) {
        return description == null || description.isBlank() ? null : description.trim();
    }
}
