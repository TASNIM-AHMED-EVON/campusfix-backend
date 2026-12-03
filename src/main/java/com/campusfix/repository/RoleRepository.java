package com.campusfix.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.campusfix.entity.Role;
import com.campusfix.enums.RoleName;

public interface RoleRepository extends JpaRepository<Role, Long> {

    Optional<Role> findByName(RoleName name);
}
