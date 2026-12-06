package com.campusfix.config;

import org.springframework.stereotype.Component;

import com.campusfix.enums.RequestStatus;
import com.campusfix.repository.ServiceRequestRepository;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import lombok.RequiredArgsConstructor;

/**
 * Publishes how many requests are in each status as campusfix_requests_by_status.
 * The counts are read from the database when Prometheus scrapes, so they are always current,
 * and a database outage gives NaN (no data) instead of an error.
 */
@Component
@RequiredArgsConstructor
public class RequestGauges implements MeterBinder {

    private final ServiceRequestRepository requestRepository;

    @Override
    public void bindTo(MeterRegistry registry) {
        for (RequestStatus status : RequestStatus.values()) {
            Gauge.builder("campusfix.requests.by.status", () -> count(status))
                    .description("Number of maintenance requests currently in each status")
                    .tag("status", status.name())
                    .register(registry);
        }
    }

    private double count(RequestStatus status) {
        try {
            return requestRepository.countByStatus(status);
        } catch (RuntimeException ex) {
            return Double.NaN;
        }
    }
}
