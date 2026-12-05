package com.campusfix.dto;

import com.campusfix.entity.Location;

public record LocationResponse(Long id, String building, String floor, String room, String description) {

    public static LocationResponse from(Location location) {
        return new LocationResponse(location.getId(), location.getBuilding(), location.getFloor(),
                location.getRoom(), location.getDescription());
    }
}
