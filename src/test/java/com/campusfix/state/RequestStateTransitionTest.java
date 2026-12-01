package com.campusfix.state;

import static com.campusfix.state.StateTestData.NOW;
import static com.campusfix.state.StateTestData.allStates;
import static com.campusfix.state.StateTestData.requestWithStatus;
import static com.campusfix.state.StateTestData.staff;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.campusfix.entity.ServiceRequest;
import com.campusfix.enums.RequestStatus;
import com.campusfix.exception.InvalidStatusTransitionException;

/** Tries every action in every status (5 x 6 = 30 combinations) and checks exactly the 6 legal ones succeed. */
class RequestStateTransitionTest {

    enum Action { ASSIGN, REJECT, START_WORK, RESOLVE, REOPEN, CLOSE }

    private static final Map<String, RequestStatus> LEGAL = Map.of(
            key(RequestStatus.SUBMITTED, Action.ASSIGN), RequestStatus.ASSIGNED,
            key(RequestStatus.ASSIGNED, Action.REJECT), RequestStatus.SUBMITTED,
            key(RequestStatus.ASSIGNED, Action.START_WORK), RequestStatus.IN_PROGRESS,
            key(RequestStatus.IN_PROGRESS, Action.RESOLVE), RequestStatus.RESOLVED,
            key(RequestStatus.RESOLVED, Action.REOPEN), RequestStatus.SUBMITTED,
            key(RequestStatus.RESOLVED, Action.CLOSE), RequestStatus.CLOSED);

    private final RequestStateResolver resolver = allStates();

    private static String key(RequestStatus status, Action action) {
        return status + ":" + action;
    }

    static Stream<Arguments> everyStatusAndAction() {
        return Arrays.stream(RequestStatus.values()).flatMap(status ->
                Arrays.stream(Action.values()).map(action ->
                        Arguments.of(status, action, LEGAL.get(key(status, action)))));
    }

    private RequestStatus perform(RequestState state, Action action, ServiceRequest request) {
        return switch (action) {
            case ASSIGN -> state.assign(request, staff());
            case REJECT -> state.reject(request);
            case START_WORK -> state.startWork(request);
            case RESOLVE -> state.resolve(request, "Replaced the faulty part", NOW);
            case REOPEN -> state.reopen(request);
            case CLOSE -> state.close(request, NOW);
        };
    }

    @ParameterizedTest(name = "{0} + {1} -> {2}")
    @MethodSource("everyStatusAndAction")
    void onlyTheDocumentedTransitionsAreAllowed(RequestStatus from, Action action, RequestStatus expected) {
        ServiceRequest request = requestWithStatus(from);
        RequestState state = resolver.resolve(from);

        if (expected == null) {
            assertThatThrownBy(() -> perform(state, action, request))
                    .isInstanceOf(InvalidStatusTransitionException.class);
            assertThat(request.getStatus()).isEqualTo(from);
        } else {
            assertThat(perform(state, action, request)).isEqualTo(expected);
            assertThat(request.getStatus()).isEqualTo(expected);
        }
    }

    @Test
    void errorMessageNamesTheStatusAndTheAction() {
        RequestState submitted = resolver.resolve(RequestStatus.SUBMITTED);

        assertThatThrownBy(() -> submitted.close(requestWithStatus(RequestStatus.SUBMITTED), NOW))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("SUBMITTED")
                .hasMessageContaining("close");
    }
}
