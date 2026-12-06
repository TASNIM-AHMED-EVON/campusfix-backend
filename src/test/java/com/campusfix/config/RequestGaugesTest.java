package com.campusfix.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import com.campusfix.enums.RequestStatus;
import com.campusfix.repository.ServiceRequestRepository;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class RequestGaugesTest {

    @Mock
    private ServiceRequestRepository requestRepository;

    @InjectMocks
    private RequestGauges gauges;

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    private double value(RequestStatus status) {
        return registry.get("campusfix.requests.by.status").tag("status", status.name()).gauge().value();
    }

    @Test
    void thereIsOneGaugePerStatusAndItReadsTheCurrentCount() {
        when(requestRepository.countByStatus(RequestStatus.SUBMITTED)).thenReturn(4L);
        when(requestRepository.countByStatus(RequestStatus.CLOSED)).thenReturn(9L);
        gauges.bindTo(registry);

        assertThat(registry.find("campusfix.requests.by.status").gauges()).hasSize(RequestStatus.values().length);
        assertThat(value(RequestStatus.SUBMITTED)).isEqualTo(4);
        assertThat(value(RequestStatus.CLOSED)).isEqualTo(9);
    }

    @Test
    void theGaugeFollowsTheDatabaseOnEveryRead() {
        when(requestRepository.countByStatus(RequestStatus.ASSIGNED)).thenReturn(1L, 2L);
        gauges.bindTo(registry);

        assertThat(value(RequestStatus.ASSIGNED)).isEqualTo(1);
        assertThat(value(RequestStatus.ASSIGNED)).isEqualTo(2);
    }

    @Test
    void aDatabaseOutageGivesNoDataInsteadOfAnError() {
        when(requestRepository.countByStatus(RequestStatus.SUBMITTED))
                .thenThrow(new DataAccessResourceFailureException("database is down"));
        gauges.bindTo(registry);

        assertThat(value(RequestStatus.SUBMITTED)).isNaN();
    }
}
