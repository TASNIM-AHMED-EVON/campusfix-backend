package com.campusfix.observer;

import java.time.Clock;
import java.time.Duration;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.RequestStatus;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;

/**
 * Observer that turns request events into Prometheus metrics:
 * <ul>
 *   <li>campusfix_requests_submitted_total (per category)</li>
 *   <li>campusfix_requests_transitions_total (per from/to status)</li>
 *   <li>campusfix_requests_resolution_time_seconds (time from submission to RESOLVED)</li>
 * </ul>
 * It runs inside the request transaction, so it must never throw.
 */
@Component
@RequiredArgsConstructor
public class RequestMetricsListener {

    private final MeterRegistry registry;
    private final Clock clock;

    @EventListener
    public void onStatusChanged(RequestStatusChangedEvent event) {
        ServiceRequest request = event.request();

        if (event.from() == null) {
            // Not named "...created": the Prometheus client reserves the suffixes _created, _total, _bucket and _info
            // and strips them from metric names, so "campusfix.requests.created" would be exported as campusfix_requests_total.
            Counter.builder("campusfix.requests.submitted")
                    .description("Maintenance requests submitted")
                    .tag("category", categoryName(request))
                    .register(registry)
                    .increment();
            return;
        }

        Counter.builder("campusfix.requests.transitions")
                .description("Status changes of maintenance requests")
                .tag("from", event.from().name())
                .tag("to", event.to().name())
                .register(registry)
                .increment();

        if (event.to() == RequestStatus.RESOLVED) {
            recordResolutionTime(request);
        }
    }

    private void recordResolutionTime(ServiceRequest request) {
        if (request.getCreatedAt() == null) {
            return;
        }
        Duration elapsed = Duration.between(request.getCreatedAt(), clock.instant());
        if (elapsed.isNegative()) {
            return;
        }
        Timer.builder("campusfix.requests.resolution.time")
                .description("Time from submission until the request was marked RESOLVED")
                .register(registry)
                .record(elapsed);
    }

    private String categoryName(ServiceRequest request) {
        return request.getCategory() == null ? "UNKNOWN" : request.getCategory().getName();
    }
}
