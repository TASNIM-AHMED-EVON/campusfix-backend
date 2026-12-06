package com.campusfix.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.campusfix.dto.AnalyticsResponse;
import com.campusfix.dto.AnalyticsResponse.DailyCount;
import com.campusfix.dto.AnalyticsResponse.StaffPerformance;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.Severity;
import com.campusfix.repository.FeedbackRepository;
import com.campusfix.repository.ServiceRequestRepository;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");

    @Mock
    private ServiceRequestRepository requestRepository;
    @Mock
    private FeedbackRepository feedbackRepository;

    private AnalyticsService service;

    @BeforeEach
    void setUp() {
        service = new AnalyticsService(requestRepository, feedbackRepository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static Object[] row(Object... values) {
        return values;
    }

    @Test
    void anEmptySystemGivesZerosAndNoAverages() {
        when(requestRepository.averageResolutionSeconds()).thenReturn(null);
        when(feedbackRepository.averageRating()).thenReturn(null);

        AnalyticsResponse result = service.build();

        assertThat(result.totalRequests()).isZero();
        assertThat(result.openRequests()).isZero();
        assertThat(result.closedRequests()).isZero();
        assertThat(result.averageResolutionHours()).isNull();
        assertThat(result.averageRating()).isNull();
        assertThat(result.feedbackCount()).isZero();
        assertThat(result.byStatus()).containsOnlyKeys("SUBMITTED", "ASSIGNED", "IN_PROGRESS", "RESOLVED", "CLOSED");
        assertThat(result.byStatus().values()).containsOnly(0L);
        assertThat(result.bySeverity()).containsOnlyKeys("LOW", "MEDIUM", "HIGH", "CRITICAL");
        assertThat(result.ratingDistribution()).containsOnlyKeys("1", "2", "3", "4", "5");
        assertThat(result.byCategory()).isEmpty();
        assertThat(result.staff()).isEmpty();
        assertThat(result.requestsPerDay()).hasSize(14);
    }

    @Test
    void totalsOpenAndClosedComeFromTheStatusCounts() {
        when(requestRepository.countGroupedByStatus()).thenReturn(List.of(
                row(RequestStatus.SUBMITTED, 3L), row(RequestStatus.ASSIGNED, 1L), row(RequestStatus.CLOSED, 6L)));
        when(requestRepository.averageResolutionSeconds()).thenReturn(null);
        when(feedbackRepository.averageRating()).thenReturn(null);

        AnalyticsResponse result = service.build();

        assertThat(result.totalRequests()).isEqualTo(10);
        assertThat(result.closedRequests()).isEqualTo(6);
        assertThat(result.openRequests()).isEqualTo(4);
        assertThat(result.byStatus()).containsEntry("SUBMITTED", 3L).containsEntry("IN_PROGRESS", 0L).containsEntry("CLOSED", 6L);
    }

    @Test
    void severitiesAndCategoriesAreReportedAsCounted() {
        when(requestRepository.countGroupedBySeverity()).thenReturn(List.of(row(Severity.HIGH, 4L), row(Severity.LOW, 1L)));
        when(requestRepository.countGroupedByCategory()).thenReturn(List.of(row("NETWORK", 7L), row("PLUMBING", 2L)));
        when(requestRepository.averageResolutionSeconds()).thenReturn(null);
        when(feedbackRepository.averageRating()).thenReturn(null);

        AnalyticsResponse result = service.build();

        assertThat(result.bySeverity()).containsEntry("HIGH", 4L).containsEntry("MEDIUM", 0L).containsEntry("LOW", 1L);
        assertThat(result.byCategory()).extracting("name", "count").containsExactly(
                org.assertj.core.groups.Tuple.tuple("NETWORK", 7L), org.assertj.core.groups.Tuple.tuple("PLUMBING", 2L));
    }

    @Test
    void ratingsAreCountedPerStarAndTheAverageIsRoundedToTwoDecimals() {
        when(feedbackRepository.countGroupedByRating()).thenReturn(List.of(row(5, 2L), row(3, 1L)));
        when(feedbackRepository.averageRating()).thenReturn(4.333333);
        when(requestRepository.averageResolutionSeconds()).thenReturn(null);

        AnalyticsResponse result = service.build();

        assertThat(result.ratingDistribution()).containsEntry("5", 2L).containsEntry("3", 1L).containsEntry("1", 0L);
        assertThat(result.feedbackCount()).isEqualTo(3);
        assertThat(result.averageRating()).isEqualTo(4.33);
    }

    @Test
    void theResolutionTimeIsShownInHoursWithOneDecimal() {
        when(requestRepository.averageResolutionSeconds()).thenReturn(5400.0, 4000.0);
        when(feedbackRepository.averageRating()).thenReturn(null);

        assertThat(service.build().averageResolutionHours()).isEqualTo(1.5);
        assertThat(service.build().averageResolutionHours()).isEqualTo(1.1);
    }

    @Test
    void theLastFourteenDaysAreFilledInIncludingDaysWithoutRequests() {
        when(requestRepository.countCreatedPerDaySince(any(Instant.class))).thenReturn(List.of(
                row(java.sql.Date.valueOf("2026-12-03"), 4L), row(java.sql.Date.valueOf("2026-12-05"), 1L)));
        when(requestRepository.averageResolutionSeconds()).thenReturn(null);
        when(feedbackRepository.averageRating()).thenReturn(null);

        List<DailyCount> days = service.build().requestsPerDay();

        assertThat(days).hasSize(14);
        assertThat(days.get(0).date()).isEqualTo(LocalDate.of(2026, 11, 22));
        assertThat(days.get(13).date()).isEqualTo(LocalDate.of(2026, 12, 5));
        assertThat(days.stream().filter(d -> d.date().equals(LocalDate.of(2026, 12, 3))).findFirst().orElseThrow().count()).isEqualTo(4);
        assertThat(days.get(13).count()).isEqualTo(1);
        assertThat(days.stream().mapToLong(DailyCount::count).sum()).isEqualTo(5);

        ArgumentCaptor<Instant> since = ArgumentCaptor.forClass(Instant.class);
        verify(requestRepository).countCreatedPerDaySince(since.capture());
        assertThat(since.getValue()).isEqualTo(Instant.parse("2026-11-22T00:00:00Z"));
    }

    @Test
    void staffNumbersAreFoldedTogetherAndTheBusiestFinisherComesFirst() {
        when(requestRepository.countGroupedByStaffAndStatus()).thenReturn(List.of(
                row(7L, "Rafi", RequestStatus.ASSIGNED, 1L),
                row(7L, "Rafi", RequestStatus.IN_PROGRESS, 2L),
                row(7L, "Rafi", RequestStatus.RESOLVED, 1L),
                row(7L, "Rafi", RequestStatus.CLOSED, 3L),
                row(8L, "Tania", RequestStatus.CLOSED, 5L)));
        when(feedbackRepository.ratingByStaff()).thenReturn(List.<Object[]>of(row(8L, 4.5, 2L)));
        when(requestRepository.averageResolutionSeconds()).thenReturn(null);
        when(feedbackRepository.averageRating()).thenReturn(null);

        List<StaffPerformance> staff = service.build().staff();

        assertThat(staff).extracting(StaffPerformance::name).containsExactly("Tania", "Rafi");
        StaffPerformance tania = staff.get(0);
        assertThat(tania.assigned()).isEqualTo(5);
        assertThat(tania.active()).isZero();
        assertThat(tania.completed()).isEqualTo(5);
        assertThat(tania.averageRating()).isEqualTo(4.5);
        assertThat(tania.ratings()).isEqualTo(2);
        StaffPerformance rafi = staff.get(1);
        assertThat(rafi.assigned()).isEqualTo(7);
        assertThat(rafi.active()).isEqualTo(3);
        assertThat(rafi.completed()).isEqualTo(4);
        assertThat(rafi.averageRating()).isNull();
        assertThat(rafi.ratings()).isZero();
    }
}
