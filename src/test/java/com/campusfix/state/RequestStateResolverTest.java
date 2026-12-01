package com.campusfix.state;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.campusfix.enums.RequestStatus;

class RequestStateResolverTest {

    @Test
    void returnsTheMatchingStateForEveryStatus() {
        RequestStateResolver resolver = StateTestData.allStates();

        for (RequestStatus status : RequestStatus.values()) {
            assertThat(resolver.resolve(status).status()).isEqualTo(status);
        }
    }

    @Test
    void failsClearlyWhenAStatusHasNoState() {
        RequestStateResolver resolver = new RequestStateResolver(List.of(new SubmittedState()));

        assertThatThrownBy(() -> resolver.resolve(RequestStatus.CLOSED))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CLOSED");
    }

    @Test
    void rejectsTwoStatesRegisteredForTheSameStatus() {
        assertThatThrownBy(() -> new RequestStateResolver(List.of(new SubmittedState(), new SubmittedState())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SUBMITTED");
    }
}
