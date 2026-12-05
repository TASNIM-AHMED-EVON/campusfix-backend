package com.campusfix.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;

import com.campusfix.dto.LocationRequest;
import com.campusfix.dto.LocationResponse;
import com.campusfix.entity.Location;
import com.campusfix.exception.DuplicateResourceException;
import com.campusfix.exception.ResourceInUseException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.repository.LocationRepository;

@ExtendWith(MockitoExtension.class)
class LocationServiceTest {

    @Mock
    private LocationRepository locationRepository;

    @InjectMocks
    private LocationService service;

    private Location lab() {
        return Location.builder().id(1L).building("CSE Building").floor("2").room("Lab 2").build();
    }

    @Test
    void getAllReturnsEveryLocation() {
        when(locationRepository.findAll(any(Sort.class))).thenReturn(List.of(lab()));

        assertThat(service.getAll()).extracting(LocationResponse::building).containsExactly("CSE Building");
    }

    @Test
    void getByIdThrowsWhenTheLocationDoesNotExist() {
        when(locationRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(9L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void createTrimsTextAndStoresEmptyTextForAMissingFloorAndRoom() {
        when(locationRepository.findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase("Library", "", ""))
                .thenReturn(Optional.empty());
        when(locationRepository.save(any(Location.class))).thenAnswer(inv -> inv.getArgument(0));

        service.create(new LocationRequest("  Library ", null, "  ", "Main reading hall"));

        ArgumentCaptor<Location> saved = ArgumentCaptor.forClass(Location.class);
        verify(locationRepository).save(saved.capture());
        assertThat(saved.getValue().getBuilding()).isEqualTo("Library");
        assertThat(saved.getValue().getFloor()).isEmpty();
        assertThat(saved.getValue().getRoom()).isEmpty();
        assertThat(saved.getValue().getDescription()).isEqualTo("Main reading hall");
    }

    @Test
    void createRejectsALocationThatAlreadyExists() {
        when(locationRepository.findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase("CSE Building", "2", "Lab 2"))
                .thenReturn(Optional.of(lab()));

        assertThatThrownBy(() -> service.create(new LocationRequest("CSE Building", "2", "Lab 2", null)))
                .isInstanceOf(DuplicateResourceException.class);

        verify(locationRepository, never()).save(any(Location.class));
    }

    @Test
    void updateChangesTheLocation() {
        Location existing = lab();
        when(locationRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(locationRepository.findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase("CSE Building", "3", "Lab 5"))
                .thenReturn(Optional.empty());
        when(locationRepository.save(existing)).thenReturn(existing);

        LocationResponse response = service.update(1L, new LocationRequest("CSE Building", "3", "Lab 5", null));

        assertThat(response.floor()).isEqualTo("3");
        assertThat(response.room()).isEqualTo("Lab 5");
    }

    @Test
    void updateMayKeepTheSameValuesBecauseTheMatchIsTheLocationItself() {
        Location existing = lab();
        when(locationRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(locationRepository.findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase("CSE Building", "2", "Lab 2"))
                .thenReturn(Optional.of(existing));
        when(locationRepository.save(existing)).thenReturn(existing);

        LocationResponse response = service.update(1L, new LocationRequest("CSE Building", "2", "Lab 2", "Renamed note"));

        assertThat(response.description()).isEqualTo("Renamed note");
    }

    @Test
    void updateRejectsValuesThatBelongToAnotherLocation() {
        Location other = Location.builder().id(2L).building("CSE Building").floor("3").room("Lab 5").build();
        when(locationRepository.findById(1L)).thenReturn(Optional.of(lab()));
        when(locationRepository.findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase("CSE Building", "3", "Lab 5"))
                .thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.update(1L, new LocationRequest("CSE Building", "3", "Lab 5", null)))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void deleteRemovesALocationThatNoRequestUses() {
        Location existing = lab();
        when(locationRepository.findById(1L)).thenReturn(Optional.of(existing));

        service.delete(1L);

        verify(locationRepository).delete(existing);
        verify(locationRepository).flush();
    }

    @Test
    void deleteOfALocationThatRequestsUseIsAConflict() {
        when(locationRepository.findById(1L)).thenReturn(Optional.of(lab()));
        doThrow(new DataIntegrityViolationException("fk")).when(locationRepository).flush();

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ResourceInUseException.class);
    }
}
