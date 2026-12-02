package com.campusfix.state;

import com.campusfix.enums.RequestStatus;

/** Records that a request moved from one status to another (used later for history and notifications). */
public record StatusTransition(RequestStatus from, RequestStatus to) {
}
