package com.campusfix.repository;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.RequestStatus;

public interface ServiceRequestRepository extends JpaRepository<ServiceRequest, Long> {

    List<ServiceRequest> findByRequesterIdOrderByCreatedAtDesc(Long requesterId);

    List<ServiceRequest> findByAssignedStaffIdOrderByCreatedAtDesc(Long staffId);

    List<ServiceRequest> findByStatusOrderByPriorityScoreDesc(RequestStatus status);

    long countByStatus(RequestStatus status);

    // ---------- numbers for the admin analytics screen ----------

    /** Rows of [status, count]. */
    @Query("select r.status, count(r) from ServiceRequest r group by r.status")
    List<Object[]> countGroupedByStatus();

    /** Rows of [category name, count], most reported first. */
    @Query("select r.category.name, count(r) from ServiceRequest r group by r.category.name order by count(r) desc")
    List<Object[]> countGroupedByCategory();

    /** Rows of [severity, count]. */
    @Query("select r.severity, count(r) from ServiceRequest r group by r.severity")
    List<Object[]> countGroupedBySeverity();

    /** Average seconds from submission until the request was marked resolved, or null when none was resolved yet. */
    @Query(value = "select cast(avg(extract(epoch from (resolved_at - created_at))) as double precision) "
            + "from service_requests where resolved_at is not null", nativeQuery = true)
    Double averageResolutionSeconds();

    /** Rows of [day (UTC), count] for requests created since the given moment. Days without requests are missing. */
    @Query(value = "select cast((created_at at time zone 'UTC') as date) as created_day, count(*) "
            + "from service_requests where created_at >= :since group by created_day order by created_day",
            nativeQuery = true)
    List<Object[]> countCreatedPerDaySince(@Param("since") Instant since);

    /** Rows of [staff id, staff name, status, count] for every request that has an assigned staff member. */
    @Query("select r.assignedStaff.id, r.assignedStaff.name, r.status, count(r) from ServiceRequest r "
            + "where r.assignedStaff is not null group by r.assignedStaff.id, r.assignedStaff.name, r.status")
    List<Object[]> countGroupedByStaffAndStatus();
}
