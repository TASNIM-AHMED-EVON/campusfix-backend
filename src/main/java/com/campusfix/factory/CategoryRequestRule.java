package com.campusfix.factory;

import com.campusfix.enums.Severity;

/** Category-specific rule used by {@link RequestFactory} when it builds a request. */
public interface CategoryRequestRule {

    /** The category this rule belongs to, in upper case (for example ELECTRICAL). */
    String categoryName();

    /** Returns the severity the new request should really have. */
    Severity adjustSeverity(Severity requested, int affectedPeople);

    /** Raises the severity to the minimum when the requester chose something lower. */
    default Severity atLeast(Severity requested, Severity minimum) {
        return requested.ordinal() >= minimum.ordinal() ? requested : minimum;
    }
}
