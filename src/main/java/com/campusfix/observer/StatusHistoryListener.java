package com.campusfix.observer;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.campusfix.entity.StatusHistory;
import com.campusfix.repository.StatusHistoryRepository;

import lombok.RequiredArgsConstructor;

/** Observer that keeps the audit trail of status changes. */
@Component
@RequiredArgsConstructor
public class StatusHistoryListener {

    private final StatusHistoryRepository statusHistoryRepository;

    @EventListener
    public void onStatusChanged(RequestStatusChangedEvent event) {
        statusHistoryRepository.save(StatusHistory.builder()
                .request(event.request())
                .oldStatus(event.from())
                .newStatus(event.to())
                .changedBy(event.actor())
                .remarks(event.remarks())
                .build());
    }
}
