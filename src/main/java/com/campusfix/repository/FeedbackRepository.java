package com.campusfix.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.campusfix.entity.Feedback;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {

    Optional<Feedback> findByRequestId(Long requestId);

    boolean existsByRequestId(Long requestId);

    @Query("select avg(f.rating) from Feedback f")
    Double averageRating();

    /** Rows of [rating, number of feedbacks with that rating]. */
    @Query("select f.rating, count(f) from Feedback f group by f.rating")
    List<Object[]> countGroupedByRating();

    /** Rows of [staff id, average rating, number of ratings] for the staff member who did the work. */
    @Query("select r.assignedStaff.id, avg(f.rating), count(f) from Feedback f join f.request r "
            + "where r.assignedStaff is not null group by r.assignedStaff.id")
    List<Object[]> ratingByStaff();
}
