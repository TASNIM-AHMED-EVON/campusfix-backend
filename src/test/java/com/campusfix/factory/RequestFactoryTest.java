package com.campusfix.factory;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.campusfix.dto.CreateRequestDto;
import com.campusfix.entity.Category;
import com.campusfix.entity.Location;
import com.campusfix.entity.Role;
import com.campusfix.entity.ServiceRequest;
import com.campusfix.entity.User;
import com.campusfix.enums.RequestStatus;
import com.campusfix.enums.RoleName;
import com.campusfix.enums.Severity;

class RequestFactoryTest {

    private final RequestFactory factory = new RequestFactory(List.of(
            new ElectricalRequestRule(), new PlumbingRequestRule(),
            new NetworkRequestRule(), new FurnitureRequestRule()));

    private final User requester = User.builder().id(1L).name("Sam").email("sam@campus.edu").password("HASHED")
            .role(Role.builder().id(1L).name(RoleName.USER).build()).build();
    private final Location location = Location.builder().id(1L).building("CSE Building").floor("2").room("Lab 2").build();

    private CreateRequestDto dto(Severity severity, int people) {
        return new CreateRequestDto(1L, "  Broken socket  ", "  The socket near the door sparks  ",
                "CSE Building", "2", "Lab 2", severity, people);
    }

    private ServiceRequest build(String categoryName, Severity severity, int people) {
        Category category = Category.builder().id(1L).name(categoryName).build();
        return factory.create(dto(severity, people), requester, category, location);
    }

    @Test
    void copiesTheSubmittedDetailsAndTrimsText() {
        ServiceRequest request = build("FURNITURE", Severity.LOW, 3);

        assertThat(request.getTitle()).isEqualTo("Broken socket");
        assertThat(request.getDescription()).isEqualTo("The socket near the door sparks");
        assertThat(request.getAffectedPeople()).isEqualTo(3);
        assertThat(request.getRequester()).isSameAs(requester);
        assertThat(request.getLocation()).isSameAs(location);
    }

    @Test
    void newRequestsStartAsSubmittedWithNoStaffAssigned() {
        ServiceRequest request = build("FURNITURE", Severity.LOW, 3);

        assertThat(request.getStatus()).isEqualTo(RequestStatus.SUBMITTED);
        assertThat(request.getAssignedStaff()).isNull();
    }

    @ParameterizedTest
    @CsvSource({
            "ELECTRICAL,LOW,MEDIUM",
            "ELECTRICAL,MEDIUM,MEDIUM",
            "ELECTRICAL,CRITICAL,CRITICAL",
            "PLUMBING,LOW,MEDIUM",
            "PLUMBING,HIGH,HIGH",
            "FURNITURE,LOW,LOW",
            "FURNITURE,CRITICAL,CRITICAL"
    })
    void categoryRulesSetTheMinimumSeverity(String category, Severity requested, Severity expected) {
        assertThat(build(category, requested, 2).getSeverity()).isEqualTo(expected);
    }

    @Test
    void aLargeNetworkOutageIsAtLeastHigh() {
        assertThat(build("NETWORK", Severity.LOW, 45).getSeverity()).isEqualTo(Severity.HIGH);
    }

    @Test
    void aSmallNetworkProblemKeepsTheRequestedSeverity() {
        assertThat(build("NETWORK", Severity.LOW, 3).getSeverity()).isEqualTo(Severity.LOW);
    }

    @Test
    void aLargeNetworkOutageIsNeverLoweredBelowWhatWasRequested() {
        assertThat(build("NETWORK", Severity.CRITICAL, 45).getSeverity()).isEqualTo(Severity.CRITICAL);
    }

    @Test
    void categoryMatchingIgnoresLetterCase() {
        assertThat(build("electrical", Severity.LOW, 2).getSeverity()).isEqualTo(Severity.MEDIUM);
    }

    @Test
    void categoriesWithoutARuleKeepTheRequestedSeverity() {
        assertThat(build("CLEANLINESS", Severity.LOW, 45).getSeverity()).isEqualTo(Severity.LOW);
    }

    @Test
    void updateReplacesTheDetailsAndAppliesTheCategoryRuleAgain() {
        ServiceRequest request = build("FURNITURE", Severity.LOW, 3);
        Category electrical = Category.builder().id(2L).name("ELECTRICAL").build();
        Location otherLocation = Location.builder().id(2L).building("Library").floor("1").room("Hall").build();

        factory.update(request, dto(Severity.LOW, 2), electrical, otherLocation);

        assertThat(request.getCategory()).isSameAs(electrical);
        assertThat(request.getLocation()).isSameAs(otherLocation);
        assertThat(request.getTitle()).isEqualTo("Broken socket");
        assertThat(request.getAffectedPeople()).isEqualTo(2);
        // ELECTRICAL raises LOW to MEDIUM, exactly as it does when a request is created
        assertThat(request.getSeverity()).isEqualTo(Severity.MEDIUM);
        assertThat(request.getRequester()).isSameAs(requester);
        assertThat(request.getStatus()).isEqualTo(RequestStatus.SUBMITTED);
    }
}
