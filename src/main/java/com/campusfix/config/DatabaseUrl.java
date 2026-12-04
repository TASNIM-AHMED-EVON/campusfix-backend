package com.campusfix.config;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Turns the database address typed into an environment variable into what the JDBC driver needs.
 *
 * Two forms are accepted:
 *   jdbc:postgresql://host:5432/database?sslmode=require            (user and password in separate variables)
 *   postgresql://user:password@host:5432/database?sslmode=require   (the form hosting dashboards show)
 *
 * Error messages never contain the address itself, because it may contain a password.
 */
public final class DatabaseUrl {

    /** A JDBC address plus the credentials to use with it. */
    public record Resolved(String jdbcUrl, String username, String password) {
    }

    private DatabaseUrl() {
    }

    /**
     * @param label    the setting name shown in error messages, for example "DB_URL"
     * @param username explicit username; when blank, the one inside the address (if any) is used
     * @param password explicit password; when blank, the one inside the address (if any) is used
     */
    public static Resolved resolve(String label, String url, String username, String password) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException(label + " is empty");
        }
        String trimmed = url.trim();

        if (trimmed.startsWith("jdbc:")) {
            return new Resolved(trimmed, username, password);
        }
        if (trimmed.startsWith("postgresql://") || trimmed.startsWith("postgres://")) {
            return fromPostgresUri(label, trimmed, username, password);
        }
        throw new IllegalArgumentException(
                label + " must start with jdbc:postgresql:// (for example jdbc:postgresql://host:5432/database)");
    }

    private static Resolved fromPostgresUri(String label, String url, String username, String password) {
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException ex) {
            throw invalid(label);
        }
        if (uri.getHost() == null) {
            // Also happens when the password contains @, # or / without being percent-encoded
            throw invalid(label);
        }

        String userFromUrl = null;
        String passwordFromUrl = null;
        String userInfo = uri.getUserInfo();
        if (userInfo != null) {
            int colon = userInfo.indexOf(':');
            userFromUrl = colon < 0 ? userInfo : userInfo.substring(0, colon);
            passwordFromUrl = colon < 0 ? null : userInfo.substring(colon + 1);
        }

        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(uri.getHost());
        if (uri.getPort() != -1) {
            jdbc.append(':').append(uri.getPort());
        }
        if (uri.getRawPath() != null) {
            jdbc.append(uri.getRawPath());
        }
        if (uri.getRawQuery() != null) {
            jdbc.append('?').append(uri.getRawQuery());
        }

        return new Resolved(
                jdbc.toString(),
                isBlank(username) ? userFromUrl : username,
                isBlank(password) ? passwordFromUrl : password);
    }

    private static IllegalArgumentException invalid(String label) {
        return new IllegalArgumentException(label + " is not a valid database address. Use "
                + "jdbc:postgresql://host:5432/database and put the username and password in their own variables");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
