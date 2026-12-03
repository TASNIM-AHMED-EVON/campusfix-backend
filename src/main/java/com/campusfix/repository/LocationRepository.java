package com.campusfix.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.campusfix.entity.Location;

public interface LocationRepository extends JpaRepository<Location, Long> {

    /** Finds an existing location with the same building, floor and room, ignoring letter case. */
    Optional<Location> findFirstByBuildingIgnoreCaseAndFloorIgnoreCaseAndRoomIgnoreCase(
            String building, String floor, String room);
}
