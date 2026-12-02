package com.campusfix.dto;

/**
 * @param activeDatabase  "primary" or "standby"
 * @param failoverEnabled whether a standby database is configured at all
 */
public record DatabaseStatusResponse(String activeDatabase, boolean failoverEnabled) {
}
