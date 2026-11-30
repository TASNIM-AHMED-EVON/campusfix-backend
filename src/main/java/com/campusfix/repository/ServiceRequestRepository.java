package com.campusfix.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.RequestStatus;

public interface ServiceRequestRepository extends JpaRepository<ServiceRequest, Long> {

    List<ServiceRequest> findByRequesterIdOrderByCreatedAtDesc(Long requesterId);

    List<ServiceRequest> findByAssignedStaffIdOrderByCreatedAtDesc(Long staffId);

    List<ServiceRequest> findByStatusOrderByPriorityScoreDesc(RequestStatus status);

    long countByStatus(RequestStatus status);
}
