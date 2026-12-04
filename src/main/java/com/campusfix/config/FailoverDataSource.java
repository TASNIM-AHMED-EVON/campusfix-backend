package com.campusfix.config;

import java.io.Closeable;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.datasource.AbstractDataSource;

/**
 * Uses the primary database, and switches to the standby when the primary cannot give a connection.
 *
 * The switch is one-way on purpose: once the standby has taken writes, silently going back to the primary
 * would hide them. The application keeps using the standby until it is restarted, and an operator decides
 * how to return (see docs/database-failover.md).
 */
public class FailoverDataSource extends AbstractDataSource implements Closeable {

    private static final Logger log = LoggerFactory.getLogger(FailoverDataSource.class);

    @FunctionalInterface
    private interface ConnectionSource {
        Connection open(DataSource dataSource) throws SQLException;
    }

    private final DataSource primary;
    private final DataSource standby;
    private final AtomicBoolean usingStandby = new AtomicBoolean(false);

    public FailoverDataSource(DataSource primary, DataSource standby) {
        this.primary = primary;
        this.standby = standby;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return connect(DataSource::getConnection);
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return connect(dataSource -> dataSource.getConnection(username, password));
    }

    public boolean isUsingStandby() {
        return usingStandby.get();
    }

    private Connection connect(ConnectionSource source) throws SQLException {
        if (!usingStandby.get()) {
            try {
                return source.open(primary);
            } catch (SQLException ex) {
                if (usingStandby.compareAndSet(false, true)) {
                    log.error("The primary database is unreachable ({}). Root cause: {}. Switching to the "
                            + "standby database until the application is restarted.", ex.getMessage(), rootCause(ex));
                }
            }
        }
        return source.open(standby);
    }

    /**
     * The connection pool only reports "request timed out"; the real reason (unknown host, wrong password,
     * refused connection) sits at the bottom of the cause chain. Passwords never appear in these messages.
     */
    static String rootCause(Throwable error) {
        Throwable root = error;
        for (int depth = 0; depth < 10 && root.getCause() != null && root.getCause() != root; depth++) {
            root = root.getCause();
        }
        return root.getClass().getSimpleName() + ": " + root.getMessage();
    }

    /** Closes both connection pools when the application shuts down. */
    @Override
    public void close() {
        closeQuietly(primary);
        closeQuietly(standby);
    }

    private void closeQuietly(DataSource dataSource) {
        if (dataSource instanceof Closeable closeable) {
            try {
                closeable.close();
            } catch (Exception ex) {
                log.warn("Could not close a database pool cleanly: {}", ex.getMessage());
            }
        }
    }
}
