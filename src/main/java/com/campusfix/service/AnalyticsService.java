package com.campusfix.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusfix.dto.AnalyticsResponse;
import com.campusfix.dto.AnalyticsResponse.CountItem;
import com.campusfix.dto.AnalyticsResponse.DailyCount;
import com.campusfix.dto.AnalyticsResponse.StaffPerformance;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.Severity;
import com.campusfix.repository.FeedbackRepository;
import com.campusfix.repository.ServiceRequestRepository;

import lombok.RequiredArgsConstructor;

/** Builds the numbers of the admin analytics screen from a handful of grouped database queries. */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    static final int DAYS = 14;

    private final ServiceRequestRepository requestRepository;
    private final FeedbackRepository feedbackRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public AnalyticsResponse build() {
        Map<RequestStatus, Long> byStatus = new EnumMap<>(RequestStatus.class);
        for (RequestStatus status : RequestStatus.values()) {
            byStatus.put(status, 0L);
        }
        for (Object[] row : requestRepository.countGroupedByStatus()) {
            byStatus.put((RequestStatus) row[0], number(row[1]));
        }
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();
        long closed = byStatus.get(RequestStatus.CLOSED);

        Map<String, Long> bySeverity = new LinkedHashMap<>();
        for (Severity severity : Severity.values()) {
            bySeverity.put(severity.name(), 0L);
        }
        for (Object[] row : requestRepository.countGroupedBySeverity()) {
            bySeverity.put(((Severity) row[0]).name(), number(row[1]));
        }

        List<CountItem> byCategory = requestRepository.countGroupedByCategory().stream()
                .map(row -> new CountItem((String) row[0], number(row[1])))
                .toList();

        Map<String, Long> ratings = new LinkedHashMap<>();
        for (int stars = 1; stars <= 5; stars++) {
            ratings.put(String.valueOf(stars), 0L);
        }
        for (Object[] row : feedbackRepository.countGroupedByRating()) {
            ratings.put(String.valueOf(((Number) row[0]).intValue()), number(row[1]));
        }
        long feedbackCount = ratings.values().stream().mapToLong(Long::longValue).sum();

        Map<String, Long> statusNames = new LinkedHashMap<>();
        byStatus.forEach((status, count) -> statusNames.put(status.name(), count));

        return new AnalyticsResponse(
                total,
                total - closed,
                closed,
                hours(requestRepository.averageResolutionSeconds()),
                round(feedbackRepository.averageRating(), 100),
                feedbackCount,
                statusNames,
                bySeverity,
                byCategory,
                ratings,
                requestsPerDay(),
                staffPerformance());
    }

    private List<DailyCount> requestsPerDay() {
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        LocalDate first = today.minusDays(DAYS - 1L);

        Map<LocalDate, Long> counts = new HashMap<>();
        for (Object[] row : requestRepository.countCreatedPerDaySince(first.atStartOfDay(ZoneOffset.UTC).toInstant())) {
            counts.put(LocalDate.parse(String.valueOf(row[0])), number(row[1]));
        }

        return first.datesUntil(today.plusDays(1))
                .map(day -> new DailyCount(day, counts.getOrDefault(day, 0L)))
                .toList();
    }

    private List<StaffPerformance> staffPerformance() {
        Map<Long, String> names = new HashMap<>();
        Map<Long, long[]> counts = new HashMap<>(); // [assigned, active, completed]
        for (Object[] row : requestRepository.countGroupedByStaffAndStatus()) {
            Long staffId = ((Number) row[0]).longValue();
            RequestStatus status = (RequestStatus) row[2];
            long count = number(row[3]);

            names.put(staffId, (String) row[1]);
            long[] totals = counts.computeIfAbsent(staffId, id -> new long[3]);
            totals[0] += count;
            if (status == RequestStatus.ASSIGNED || status == RequestStatus.IN_PROGRESS) {
                totals[1] += count;
            }
            if (status == RequestStatus.RESOLVED || status == RequestStatus.CLOSED) {
                totals[2] += count;
            }
        }

        Map<Long, Double> averages = new HashMap<>();
        Map<Long, Long> ratingCounts = new HashMap<>();
        for (Object[] row : feedbackRepository.ratingByStaff()) {
            Long staffId = ((Number) row[0]).longValue();
            averages.put(staffId, round(((Number) row[1]).doubleValue(), 100));
            ratingCounts.put(staffId, number(row[2]));
        }

        return counts.entrySet().stream()
                .map(entry -> new StaffPerformance(entry.getKey(), names.get(entry.getKey()),
                        entry.getValue()[0], entry.getValue()[1], entry.getValue()[2],
                        averages.get(entry.getKey()), ratingCounts.getOrDefault(entry.getKey(), 0L)))
                .sorted(Comparator.comparingLong(StaffPerformance::completed).reversed()
                        .thenComparing(StaffPerformance::name))
                .toList();
    }

    private static long number(Object value) {
        return ((Number) value).longValue();
    }

    private static Double hours(Double seconds) {
        return seconds == null ? null : round(seconds / 3600.0, 10);
    }

    /** Rounds to a fixed number of decimals: 100 gives two decimals, 10 gives one. Null stays null. */
    private static Double round(Double value, int scale) {
        return value == null ? null : Math.round(value * scale) / (double) scale;
    }
}
