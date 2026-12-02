package com.campusfix.state;

import static com.campusfix.state.StateTestData.NOW;
import static com.campusfix.state.StateTestData.requestWithStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.RequestStatus;
import com.campusfix.exception.InvalidRequestException;

class InProgressStateTest {

    private final InProgressState state = new InProgressState();

    @Test
    void resolveStoresTrimmedNotesAndTheResolutionTime() {
        ServiceRequest request = requestWithStatus(RequestStatus.IN_PROGRESS);

        RequestStatus result = state.resolve(request, "  Network switch replaced  ", NOW);

        assertThat(result).isEqualTo(RequestStatus.RESOLVED);
        assertThat(request.getResolutionNotes()).isEqualTo("Network switch replaced");
        assertThat(request.getResolvedAt()).isEqualTo(NOW);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void resolveRequiresRepairNotes(String notes) {
        ServiceRequest request = requestWithStatus(RequestStatus.IN_PROGRESS);

        assertThatThrownBy(() -> state.resolve(request, notes, NOW))
                .isInstanceOf(InvalidRequestException.class);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.IN_PROGRESS);
        assertThat(request.getResolvedAt()).isNull();
    }
}
