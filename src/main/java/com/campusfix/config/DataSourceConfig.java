package com.campusfix.config;

import javax.sql.DataSource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Builds the application's DataSource.
 * Without STANDBY_DB_URL it is a plain connection pool for the primary database.
 * With a standby configured it is a {@link FailoverDataSource} over two pools.
 */
@Configuration
public class DataSourceConfig {

    private static final int PRIMARY_POOL_SIZE = 5;
    private static final int STANDBY_POOL_SIZE = 3;

    /**
     * How long to wait for a connection before giving up. Failing quickly matters, because every request waits this
     * long before the application switches to the standby, but a cold free-plan instance needs more than 5 seconds.
     * Override with DB_CONNECTION_TIMEOUT_MS.
     */
    private static final long DEFAULT_CONNECTION_TIMEOUT_MS = 10_000;

    @Bean
    @Primary
    public DataSource dataSource(Environment environment) {
        // Check both addresses first, so a mistake in one cannot leave a connection pool open
        DatabaseUrl.Resolved primaryDatabase = DatabaseUrl.resolve(
                "DB_URL",
                environment.getRequiredProperty("spring.datasource.url"),
                environment.getProperty("spring.datasource.username"),
                environment.getProperty("spring.datasource.password"));

        String standbyUrl = environment.getProperty("app.standby.url", "");
        DatabaseUrl.Resolved standbyDatabase = standbyUrl.isBlank() ? null : DatabaseUrl.resolve(
                "STANDBY_DB_URL",
                standbyUrl,
                environment.getProperty("app.standby.username"),
                environment.getProperty("app.standby.password"));

        long timeoutMs = environment.getProperty("app.db.connection-timeout-ms", Long.class, DEFAULT_CONNECTION_TIMEOUT_MS);

        HikariDataSource primary = createPool("primary", primaryDatabase, PRIMARY_POOL_SIZE, 1, timeoutMs);
        if (standbyDatabase == null) {
            return primary;
        }
        HikariDataSource standby = createPool("standby", standbyDatabase, STANDBY_POOL_SIZE, 0, timeoutMs);
        return new FailoverDataSource(primary, standby);
    }

    private HikariDataSource createPool(String name, DatabaseUrl.Resolved database, int maxPoolSize, int minIdle,
            long connectionTimeoutMs) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("campusfix-" + name);
        config.setJdbcUrl(database.jdbcUrl());
        config.setUsername(database.username());
        config.setPassword(database.password());
        config.setMaximumPoolSize(maxPoolSize);
        config.setMinimumIdle(minIdle);
        config.setConnectionTimeout(connectionTimeoutMs);
        // Start even when the database is down, so the application can still come up on the other one
        config.setInitializationFailTimeout(-1);
        return new HikariDataSource(config);
    }
}
