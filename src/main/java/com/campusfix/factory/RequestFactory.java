package com.campusfix.factory;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.campusfix.dto.CreateRequestDto;
import com.campusfix.entity.Category;
import com.campusfix.entity.Location;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.Severity;

/**
 * Factory pattern: builds a new request and applies the rule that belongs to its category.
 * New categories added by an admin simply get no adjustment, and a new rule class is picked up automatically.
 */
@Component
public class RequestFactory {

    private static final CategoryRequestRule NO_ADJUSTMENT = new CategoryRequestRule() {
        @Override
        public String categoryName() {
            return "DEFAULT";
        }

        @Override
        public Severity adjustSeverity(Severity requested, int affectedPeople) {
            return requested;
        }
    };

    private final Map<String, CategoryRequestRule> rulesByCategory = new HashMap<>();

    public RequestFactory(List<CategoryRequestRule> rules) {
        for (CategoryRequestRule rule : rules) {
            rulesByCategory.put(rule.categoryName().toUpperCase(Locale.ROOT), rule);
        }
    }

    public ServiceRequest create(CreateRequestDto dto, User requester, Category category, Location location) {
        return ServiceRequest.builder()
                .requester(requester)
                .category(category)
                .location(location)
                .title(dto.title().trim())
                .description(dto.description().trim())
                .severity(ruleFor(category).adjustSeverity(dto.severity(), dto.affectedPeople()))
                .affectedPeople(dto.affectedPeople())
                .build();
    }

    /** Applies edited details to an existing request, using the same category rule as creation. */
    public void update(ServiceRequest request, CreateRequestDto dto, Category category, Location location) {
        request.setCategory(category);
        request.setLocation(location);
        request.setTitle(dto.title().trim());
        request.setDescription(dto.description().trim());
        request.setSeverity(ruleFor(category).adjustSeverity(dto.severity(), dto.affectedPeople()));
        request.setAffectedPeople(dto.affectedPeople());
    }

    private CategoryRequestRule ruleFor(Category category) {
        return rulesByCategory.getOrDefault(category.getName().toUpperCase(Locale.ROOT), NO_ADJUSTMENT);
    }
}
