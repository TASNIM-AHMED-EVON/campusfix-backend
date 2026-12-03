package com.campusfix.state;

import java.time.Instant;

import org.springframework.stereotype.Component;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.RequestStatus;
import com.campusfix.exception.InvalidRequestException;

/** Repair under way. The only legal action is resolve, which needs repair notes. */
@Component
public class InProgressState extends AbstractRequestState {

    @Override
    public RequestStatus status() {
        return RequestStatus.IN_PROGRESS;
    }

    @Override
    public RequestStatus resolve(ServiceRequest request, String resolutionNotes, Instant now) {
        if (resolutionNotes == null || resolutionNotes.isBlank()) {
            throw new InvalidRequestException("Resolution notes are required to resolve a request");
        }
        request.setResolutionNotes(resolutionNotes.trim());
        request.setResolvedAt(now);
        return moveTo(request, RequestStatus.RESOLVED);
    }
}
