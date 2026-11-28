package com.campusfix.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.campusfix.entity.Location;

public interface LocationRepository extends JpaRepository<Location, Long> {
}
