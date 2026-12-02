package com.campusfix.controller;

import javax.sql.DataSource;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.campusfix.config.FailoverDataSource;
import com.campusfix.dto.DatabaseStatusResponse;

import lombok.RequiredArgsConstructor;

/** Lets an administrator see which database the application is currently using. */
@RestController
@RequestMapping("/api/admin/database")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class DatabaseStatusController {

    private final DataSource dataSource;

    @GetMapping
    public DatabaseStatusResponse status() {
        if (dataSource instanceof FailoverDataSource failover) {
            return new DatabaseStatusResponse(failover.isUsingStandby() ? "standby" : "primary", true);
        }
        return new DatabaseStatusResponse("primary", false);
    }
}
