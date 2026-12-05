package com.campusfix.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.campusfix.entity.Assignment;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

    /** The most recent assignment of a request, which is the one currently in force. */
    Optional<Assignment> findFirstByRequestIdOrderByAssignedAtDesc(Long requestId);

    void deleteByRequestId(Long requestId);
}
