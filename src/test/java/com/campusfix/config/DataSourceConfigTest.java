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

    @Test
    void aStandbyAddressInPostgresqlFormIsAcceptedAndConverted() throws IOException {
        DataSource dataSource = config.dataSource(primaryOnly()
                .withProperty("app.standby.url", "postgresql://standby-user:standby-pw@localhost:1/standby"));

        assertThat(dataSource).isInstanceOf(FailoverDataSource.class);
        close(dataSource);
    }

    @Test
    void aBadStandbyAddressStopsTheApplicationWithoutShowingItsPassword() {
        MockEnvironment environment = primaryOnly()
                .withProperty("app.standby.url", "mysql://standby-user:standby-pw@localhost/standby");

        assertThatThrownBy(() -> config.dataSource(environment))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("STANDBY_DB_URL")
                .hasMessageNotContaining("standby-pw");
    }

    @Test
    void aPrimaryAddressInPostgresqlFormIsAcceptedToo() throws IOException {
        DataSource dataSource = config.dataSource(new MockEnvironment()
                .withProperty("spring.datasource.url", "postgresql://app:secret@localhost:1/primary"));

        assertThat(dataSource).isInstanceOf(HikariDataSource.class);
        assertThat(((HikariDataSource) dataSource).getJdbcUrl()).isEqualTo("jdbc:postgresql://localhost:1/primary");
        assertThat(((HikariDataSource) dataSource).getUsername()).isEqualTo("app");
        close(dataSource);
    }

    @Test
    void theConnectionTimeoutDefaultsToTenSeconds() throws IOException {
        DataSource dataSource = config.dataSource(primaryOnly());

        assertThat(((HikariDataSource) dataSource).getConnectionTimeout()).isEqualTo(10_000L);
        close(dataSource);
    }

    @Test
    void theConnectionTimeoutCanBeChanged() throws IOException {
        DataSource dataSource = config.dataSource(primaryOnly().withProperty("app.db.connection-timeout-ms", "20000"));

        assertThat(((HikariDataSource) dataSource).getConnectionTimeout()).isEqualTo(20_000L);
        close(dataSource);
    }
}
