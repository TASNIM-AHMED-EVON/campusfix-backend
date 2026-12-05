package com.campusfix.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.campusfix.entity.StatusHistory;

public interface StatusHistoryRepository extends JpaRepository<StatusHistory, Long> {

    List<StatusHistory> findByRequestIdOrderByChangedAtAsc(Long requestId);

    void deleteByRequestId(Long requestId);
}
