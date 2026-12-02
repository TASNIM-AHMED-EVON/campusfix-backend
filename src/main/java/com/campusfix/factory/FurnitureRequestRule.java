package com.campusfix.factory;

import org.springframework.stereotype.Component;

import com.campusfix.enums.Severity;

/** Furniture damage keeps the severity chosen by the requester. */
@Component
public class FurnitureRequestRule implements CategoryRequestRule {

    @Override
    public String categoryName() {
        return "FURNITURE";
    }

    @Override
    public Severity adjustSeverity(Severity requested, int affectedPeople) {
        return requested;
    }
}
