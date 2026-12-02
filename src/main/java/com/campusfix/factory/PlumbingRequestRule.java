package com.campusfix.factory;

import org.springframework.stereotype.Component;

import com.campusfix.enums.Severity;

/** Leaks damage buildings quickly, so plumbing requests are never rated below MEDIUM. */
@Component
public class PlumbingRequestRule implements CategoryRequestRule {

    @Override
    public String categoryName() {
        return "PLUMBING";
    }

    @Override
    public Severity adjustSeverity(Severity requested, int affectedPeople) {
        return atLeast(requested, Severity.MEDIUM);
    }
}
