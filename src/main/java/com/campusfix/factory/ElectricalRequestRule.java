package com.campusfix.factory;

import org.springframework.stereotype.Component;

import com.campusfix.enums.Severity;

/** Electrical faults can be dangerous, so they are never rated below MEDIUM. */
@Component
public class ElectricalRequestRule implements CategoryRequestRule {

    @Override
    public String categoryName() {
        return "ELECTRICAL";
    }

    @Override
    public Severity adjustSeverity(Severity requested, int affectedPeople) {
        return atLeast(requested, Severity.MEDIUM);
    }
}
