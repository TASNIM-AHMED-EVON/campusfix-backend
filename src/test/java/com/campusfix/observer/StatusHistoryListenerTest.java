package com.campusfix.observer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.campusfix.entity.Role;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.StatusHistory;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.repository.StatusHistoryRepository;

@ExtendWith(MockitoExtension.class)
class StatusHistoryListenerTest {

    @Mock
    private StatusHistoryRepository statusHistoryRepository;

    @InjectMocks
    private StatusHistoryListener listener;

    private final User staff = User.builder().id(7L).name("Staff").email("staff@campus.edu").password("HASHED")
            .role(Role.builder().id(2L).name(RoleName.MAINTENANCE).build()).build();
    private final ServiceRequest request = ServiceRequest.builder().id(10L).build();

    @Test
    void recordsTheTransitionWithWhoChangedItAndWhy() {
        listener.onStatusChanged(new RequestStatusChangedEvent(
                request, RequestStatus.ASSIGNED, RequestStatus.SUBMITTED, staff, "Not my area"));

        ArgumentCaptor<StatusHistory> saved = ArgumentCaptor.forClass(StatusHistory.class);
        verify(statusHistoryRepository).save(saved.capture());
        StatusHistory history = saved.getValue();
        assertThat(history.getRequest()).isSameAs(request);
        assertThat(history.getOldStatus()).isEqualTo(RequestStatus.ASSIGNED);
        assertThat(history.getNewStatus()).isEqualTo(RequestStatus.SUBMITTED);
        assertThat(history.getChangedBy()).isSameAs(staff);
        assertThat(history.getRemarks()).isEqualTo("Not my area");
    }

    @Test
    void theFirstEntryHasNoOldStatus() {
        listener.onStatusChanged(new RequestStatusChangedEvent(request, null, RequestStatus.SUBMITTED, staff, null));

        ArgumentCaptor<StatusHistory> saved = ArgumentCaptor.forClass(StatusHistory.class);
        verify(statusHistoryRepository).save(saved.capture());
        assertThat(saved.getValue().getOldStatus()).isNull();
        assertThat(saved.getValue().getNewStatus()).isEqualTo(RequestStatus.SUBMITTED);
    }
}
