package com.campusfix.observer;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.campusfix.entity.Category;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class RequestMetricsListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final RequestMetricsListener listener =
            new RequestMetricsListener(registry, Clock.fixed(NOW, ZoneOffset.UTC));
    private final User actor = User.builder().id(1L).name("Sam").build();

    private ServiceRequest request(String category, Instant createdAt) {
        return ServiceRequest.builder().id(10L).category(Category.builder().id(1L).name(category).build())
                .createdAt(createdAt).build();
    }

    private void fire(ServiceRequest request, RequestStatus from, RequestStatus to) {
        listener.onStatusChanged(new RequestStatusChangedEvent(request, from, to, actor, null));
    }

    private double created(String category) {
        return registry.get("campusfix.requests.submitted").tag("category", category).counter().count();
    }

    @Test
    void aNewRequestIsCountedPerCategory() {
        fire(request("NETWORK", NOW), null, RequestStatus.SUBMITTED);
        fire(request("NETWORK", NOW), null, RequestStatus.SUBMITTED);
        fire(request("PLUMBING", NOW), null, RequestStatus.SUBMITTED);

        assertThat(created("NETWORK")).isEqualTo(2);
        assertThat(created("PLUMBING")).isEqualTo(1);
    }

    @Test
    void creationIsNotCountedAsATransition() {
        fire(request("NETWORK", NOW), null, RequestStatus.SUBMITTED);

        assertThat(registry.find("campusfix.requests.transitions").counters()).isEmpty();
    }

    @Test
    void everyStatusChangeIsCountedByFromAndTo() {
        ServiceRequest request = request("NETWORK", NOW);

        fire(request, RequestStatus.SUBMITTED, RequestStatus.ASSIGNED);
        fire(request, RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS);
        fire(request, RequestStatus.SUBMITTED, RequestStatus.ASSIGNED);

        assertThat(registry.get("campusfix.requests.transitions")
                .tag("from", "SUBMITTED").tag("to", "ASSIGNED").counter().count()).isEqualTo(2);
        assertThat(registry.get("campusfix.requests.transitions")
                .tag("from", "ASSIGNED").tag("to", "IN_PROGRESS").counter().count()).isEqualTo(1);
    }

    @Test
    void theTimeToResolveIsRecordedWhenARequestIsResolved() {
        fire(request("NETWORK", NOW.minusSeconds(7200)), RequestStatus.IN_PROGRESS, RequestStatus.RESOLVED);

        var timer = registry.get("campusfix.requests.resolution.time").timer();
        assertThat(timer.count()).isEqualTo(1);
        assertThat(timer.totalTime(java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(7200);
    }

    @Test
    void otherChangesDoNotRecordAResolutionTime() {
        fire(request("NETWORK", NOW.minusSeconds(60)), RequestStatus.RESOLVED, RequestStatus.CLOSED);

        assertThat(registry.find("campusfix.requests.resolution.time").timers()).isEmpty();
    }

    @Test
    void aMissingOrFutureCreationTimeNeverBreaksTheRequest() {
        fire(request("NETWORK", null), RequestStatus.IN_PROGRESS, RequestStatus.RESOLVED);
        fire(request("NETWORK", NOW.plusSeconds(60)), RequestStatus.IN_PROGRESS, RequestStatus.RESOLVED);

        assertThat(registry.find("campusfix.requests.resolution.time").timers()).isEmpty();
    }

    @Test
    void aRequestWithoutACategoryIsStillCounted() {
        ServiceRequest request = ServiceRequest.builder().id(10L).build();

        fire(request, null, RequestStatus.SUBMITTED);

        assertThat(created("UNKNOWN")).isEqualTo(1);
    }
}
