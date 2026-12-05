package com.campusfix.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Everything the admin analytics screen shows, calculated in one call. */
public record AnalyticsResponse(
        long totalRequests,
        long openRequests,
        long closedRequests,
        /** Average hours from submission until resolved; null until a request has been resolved. */
        Double averageResolutionHours,
        /** Average star rating (1-5, two decimals); null until there is feedback. */
        Double averageRating,
        long feedbackCount,
        /** Every status appears, with 0 when empty. */
        Map<String, Long> byStatus,
        Map<String, Long> bySeverity,
        /** Most reported first. */
        List<CountItem> byCategory,
        /** Keys "1" to "5", with 0 when nobody gave that rating. */
        Map<String, Long> ratingDistribution,
        /** The last 14 days (UTC), including days without requests. */
        List<DailyCount> requestsPerDay,
        List<StaffPerformance> staff) {

    public record CountItem(String name, long count) {
    }

    public record DailyCount(LocalDate date, long count) {
    }

    /**
     * @param assigned  every request ever given to this person that they still hold (all statuses)
     * @param active    currently ASSIGNED or IN_PROGRESS
     * @param completed RESOLVED or CLOSED
     * @param averageRating average of the ratings on this person's requests, or null
     * @param ratings   how many ratings that average is based on
     */
    public record StaffPerformance(Long staffId, String name, long assigned, long active, long completed,
            Double averageRating, long ratings) {
    }
}
