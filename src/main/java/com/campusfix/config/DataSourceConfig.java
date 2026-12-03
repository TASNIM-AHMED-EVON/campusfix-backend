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

    /** Failing quickly matters: every request waits this long before the application switches to the standby. */
    private static final long CONNECTION_TIMEOUT_MS = 5_000;

    @Bean
    @Primary
    public DataSource dataSource(Environment environment) {
        HikariDataSource primary = createPool(
                "primary",
                environment.getRequiredProperty("spring.datasource.url"),
                environment.getProperty("spring.datasource.username"),
                environment.getProperty("spring.datasource.password"),
                PRIMARY_POOL_SIZE,
                1);

        String standbyUrl = environment.getProperty("app.standby.url", "");
        if (standbyUrl.isBlank()) {
            return primary;
        }

        HikariDataSource standby = createPool(
                "standby",
                standbyUrl,
                environment.getProperty("app.standby.username"),
                environment.getProperty("app.standby.password"),
                STANDBY_POOL_SIZE,
                0);
        return new FailoverDataSource(primary, standby);
    }

    private HikariDataSource createPool(String name, String url, String username, String password,
            int maxPoolSize, int minIdle) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("campusfix-" + name);
        config.setJdbcUrl(url);
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(maxPoolSize);
        config.setMinimumIdle(minIdle);
        config.setConnectionTimeout(CONNECTION_TIMEOUT_MS);
        // Start even when the database is down, so the application can still come up on the other one
        config.setInitializationFailTimeout(-1);
        return new HikariDataSource(config);
    }
}
