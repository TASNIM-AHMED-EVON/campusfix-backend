package com.campusfix.factory;

import org.springframework.stereotype.Component;

import com.campusfix.enums.Severity;

/** A network outage that hits 20 or more people (a class or a lab) is at least HIGH. */
@Component
public class NetworkRequestRule implements CategoryRequestRule {

    static final int LARGE_OUTAGE_PEOPLE = 20;

    @Override
    public String categoryName() {
        return "NETWORK";
    }

    @Override
    public Severity adjustSeverity(Severity requested, int affectedPeople) {
        if (affectedPeople >= LARGE_OUTAGE_PEOPLE) {
            return atLeast(requested, Severity.HIGH);
        }
        return requested;
    }
}
