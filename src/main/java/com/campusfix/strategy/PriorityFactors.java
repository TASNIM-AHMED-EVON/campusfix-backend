package com.campusfix.strategy;

import java.time.Duration;
import java.time.Instant;

/** Normalized, bounded inputs shared by the priority strategies. */
public final class PriorityFactors {

    /** One waiting point is earned for every 12 hours a request has been open. */
    static final long HOURS_PER_WAITING_POINT = 12;

    /** Waiting time can never add more than this many points (reached after 3 days). */
    public static final int MAX_WAITING_SCORE = 6;

    private PriorityFactors() {
    }

    /** Maps a raw head-count to a level from 1 to 4 so a huge number cannot dominate the score. */
    public static int affectedPeopleLevel(int affectedPeople) {
        if (affectedPeople <= 5) {
            return 1;
        }
        if (affectedPeople <= 20) {
            return 2;
        }
        if (affectedPeople <= 50) {
            return 3;
        }
        return 4;
    }

    /** Waiting score from 0 to {@link #MAX_WAITING_SCORE}; an unsaved request has not waited yet. */
    public static int waitingScore(Instant createdAt, Instant now) {
        if (createdAt == null || now == null) {
            return 0;
        }
        long hours = Duration.between(createdAt, now).toHours();
        if (hours <= 0) {
            return 0;
        }
        return (int) Math.min(hours / HOURS_PER_WAITING_POINT, MAX_WAITING_SCORE);
    }
}
