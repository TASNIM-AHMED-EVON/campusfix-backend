package com.campusfix.service;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campusfix.dto.LocationRequest;
import com.campusfix.dto.LocationResponse;
import com.campusfix.entity.Location;
import com.campusfix.exception.DuplicateResourceException;
import com.campusfix.exception.ResourceInUseException;
import com.campusfix.exception.ResourceNotFoundException;
import com.campusfix.repository.LocationRepository;

import lombok.RequiredArgsConstructor;

/** Read for everyone; create, update and delete are admin-only (enforced in the controller). */
@Service
@RequiredArgsConstructor
public class LocationService {

    private final LocationRepository locationRepository;

    @Transactional(readOnly = true)
    public List<LocationResponse> getAll() {
        return locationRepository.findAll(Sort.by("building", "floor", "room")).stream()
                .map(LocationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public LocationResponse getById(Long id) {
        return LocationResponse.from(find(id));
    }

    @Transactional
    public LocationResponse create(LocationRequest request) {
        String building = request.building().trim();
        String floor = clean(request.floor());
        String room = clean(request.room());
        rejectDuplicate(building, floor, room, null);

        Location location = Location.builder()
                .building(building).floor(floor).room(room)
                .description(cleanDescription(request.description()))
                .build();
        return LocationResponse.from(locationRepository.save(location));
    }

    @Transactional
    public LocationResponse update(Long id, LocationRequest request) {
        Location location = find(id);
        String building = request.building().trim();
        String floor = clean(request.floor());
        String room = clean(request.room());
        rejectDuplicate(building, floor, room, id);

        location.setBuilding(building);
        location.setFloor(floor);
        location.setRoom(room);
        location.setDescription(cleanDescription(request.description()));
        return LocationResponse.from(locationRepository.save(location));
    }

    /** A location that requests still use cannot be deleted. */
    @Transactional
    public void delete(Long id) {
        Location location = find(id);
        try {
            locationRepository.delete(location);
            locationRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ResourceInUseException("Location " + location.getBuilding() + " is used by existing requests and cannot be deleted.");
        }
    }

    /** Two locations with the same building, floor and room (ignoring letter case) would break request creation. */
    private void rejectDuplicate(String building, String floor, String room, Long ownId) {
        locationRepository.findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase(building, floor, room)
                .filter(existing -> !existing.getId().equals(ownId))
                .ifPresent(existing -> {
                    throw new DuplicateResourceException("This location already exists (id " + existing.getId() + ")");
                });
    }

    private Location find(Long id) {
        return locationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Location not found: " + id));
    }

    /** A missing floor or room is stored as empty text, the same way request creation stores it. */
    private String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private String cleanDescription(String description) {
        return description == null || description.isBlank() ? null : description.trim();
    }
}
