package com.campusfix.support;

import java.time.Instant;

import com.campusfix.entity.Category;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.Severity;

/** Builds in-memory requests for unit tests. */
public final class TestRequests {

    private TestRequests() {
    }

    public static ServiceRequest request(Severity severity, int affectedPeople, String categoryName, Instant createdAt) {
        return ServiceRequest.builder()
                .severity(severity)
                .affectedPeople(affectedPeople)
                .category(Category.builder().name(categoryName).build())
                .createdAt(createdAt)
                .build();
    }
}
