package com.campusfix.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.Closeable;
import java.io.IOException;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.zaxxer.hikari.HikariDataSource;

/** These tests only build the pools. With initialization-fail-timeout -1 nothing connects to a database. */
class DataSourceConfigTest {

    private final DataSourceConfig config = new DataSourceConfig();

    private MockEnvironment primaryOnly() {
        return new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://localhost:1/primary")
                .withProperty("spring.datasource.username", "app")
                .withProperty("spring.datasource.password", "secret");
    }

    private void close(DataSource dataSource) throws IOException {
        ((Closeable) dataSource).close();
    }

    @Test
    void withoutAStandbyItIsAPlainPoolForThePrimary() throws IOException {
        DataSource dataSource = config.dataSource(primaryOnly());

        assertThat(dataSource).isInstanceOf(HikariDataSource.class);
        assertThat(((HikariDataSource) dataSource).getJdbcUrl()).isEqualTo("jdbc:postgresql://localhost:1/primary");
        close(dataSource);
    }

    @Test
    void aBlankStandbyUrlMeansNoFailover() throws IOException {
        DataSource dataSource = config.dataSource(primaryOnly().withProperty("app.standby.url", "   "));

        assertThat(dataSource).isInstanceOf(HikariDataSource.class);
        close(dataSource);
    }

    @Test
    void aConfiguredStandbyEnablesFailover() throws IOException {
        DataSource dataSource = config.dataSource(primaryOnly()
                .withProperty("app.standby.url", "jdbc:postgresql://localhost:1/standby")
                .withProperty("app.standby.username", "standby-user")
                .withProperty("app.standby.password", "standby-secret"));

        assertThat(dataSource).isInstanceOf(FailoverDataSource.class);
        assertThat(((FailoverDataSource) dataSource).isUsingStandby()).isFalse();
        close(dataSource);
    }

    @Test
    void aMissingPrimaryUrlStopsTheApplicationAtStartup() {
        MockEnvironment withoutUrl = new MockEnvironment();

        assertThatThrownBy(() -> config.dataSource(withoutUrl))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("spring.datasource.url");
    }
}
