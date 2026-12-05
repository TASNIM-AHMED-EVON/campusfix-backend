package com.campusfix.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.campusfix.entity.Notification;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<Notification> findByUserIdAndReadFalseOrderByCreatedAtDesc(Long userId);

    long countByUserIdAndReadFalse(Long userId);

    void deleteByRequestId(Long requestId);
}
