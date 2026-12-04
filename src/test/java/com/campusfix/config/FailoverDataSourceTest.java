package com.campusfix.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.io.Closeable;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FailoverDataSourceTest {

    private DataSource primary;
    private DataSource standby;
    private Connection primaryConnection;
    private Connection standbyConnection;
    private FailoverDataSource failover;

    @BeforeEach
    void setUp() throws SQLException {
        primary = mock(DataSource.class);
        standby = mock(DataSource.class);
        primaryConnection = mock(Connection.class);
        standbyConnection = mock(Connection.class);
        when(primary.getConnection()).thenReturn(primaryConnection);
        when(standby.getConnection()).thenReturn(standbyConnection);
        failover = new FailoverDataSource(primary, standby);
    }

    @Test
    void usesThePrimaryWhileItIsHealthy() throws SQLException {
        assertThat(failover.getConnection()).isSameAs(primaryConnection);

        assertThat(failover.isUsingStandby()).isFalse();
        verify(standby, never()).getConnection();
    }

    @Test
    void switchesToTheStandbyWhenThePrimaryCannotConnect() throws SQLException {
        when(primary.getConnection()).thenThrow(new SQLException("connection refused"));

        assertThat(failover.getConnection()).isSameAs(standbyConnection);

        assertThat(failover.isUsingStandby()).isTrue();
    }

    @Test
    void staysOnTheStandbyAfterSwitchingEvenIfThePrimaryRecovers() throws SQLException {
        when(primary.getConnection()).thenThrow(new SQLException("down")).thenReturn(primaryConnection);

        failover.getConnection();
        Connection second = failover.getConnection();

        assertThat(second).isSameAs(standbyConnection);
        verify(primary, times(1)).getConnection();
    }

    @Test
    void failsWhenBothDatabasesAreDown() throws SQLException {
        when(primary.getConnection()).thenThrow(new SQLException("primary down"));
        when(standby.getConnection()).thenThrow(new SQLException("standby down"));

        assertThatThrownBy(() -> failover.getConnection())
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("standby down");
    }

    @Test
    void connectionsWithCredentialsFailOverToo() throws SQLException {
        when(primary.getConnection("app", "secret")).thenThrow(new SQLException("down"));
        when(standby.getConnection("app", "secret")).thenReturn(standbyConnection);

        assertThat(failover.getConnection("app", "secret")).isSameAs(standbyConnection);
        assertThat(failover.isUsingStandby()).isTrue();
    }

    @Test
    void closingShutsDownBothPools() throws IOException {
        DataSource closeablePrimary = mock(DataSource.class, withSettings().extraInterfaces(Closeable.class));
        DataSource closeableStandby = mock(DataSource.class, withSettings().extraInterfaces(Closeable.class));

        new FailoverDataSource(closeablePrimary, closeableStandby).close();

        verify((Closeable) closeablePrimary).close();
        verify((Closeable) closeableStandby).close();
    }

    @Test
    void aPoolThatFailsToCloseDoesNotStopTheOtherFromClosing() throws IOException {
        DataSource closeablePrimary = mock(DataSource.class, withSettings().extraInterfaces(Closeable.class));
        DataSource closeableStandby = mock(DataSource.class, withSettings().extraInterfaces(Closeable.class));
        org.mockito.Mockito.doThrow(new IOException("boom")).when((Closeable) closeablePrimary).close();

        new FailoverDataSource(closeablePrimary, closeableStandby).close();

        verify((Closeable) closeableStandby).close();
    }

    @Test
    void rootCauseDescribesTheInnermostError() {
        Exception unknownHost = new java.net.UnknownHostException("<host>.singapore-postgres.render.com");
        Exception wrapped = new SQLException("The connection attempt failed.", unknownHost);
        Exception top = new SQLException("pool - Connection is not available, request timed out after 5000ms", wrapped);

        assertThat(FailoverDataSource.rootCause(top))
                .isEqualTo("UnknownHostException: <host>.singapore-postgres.render.com");
    }

    @Test
    void rootCauseOfAnErrorWithoutACauseIsTheErrorItself() {
        assertThat(FailoverDataSource.rootCause(new SQLException("password authentication failed for user \"app\"")))
                .isEqualTo("SQLException: password authentication failed for user \"app\"");
    }

    @Test
    void rootCauseCopesWithAnErrorThatHasNoMessage() {
        assertThat(FailoverDataSource.rootCause(new IllegalStateException()))
                .isEqualTo("IllegalStateException: null");
    }
}
