package com.campusfix.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class DatabaseUrlTest {

    @Test
    void aJdbcAddressIsKeptAsItIsTogetherWithTheGivenCredentials() {
        DatabaseUrl.Resolved resolved = DatabaseUrl.resolve(
                "DB_URL", "jdbc:postgresql://db.example.com:5432/app?sslmode=require", "user", "secret");

        assertThat(resolved.jdbcUrl()).isEqualTo("jdbc:postgresql://db.example.com:5432/app?sslmode=require");
        assertThat(resolved.username()).isEqualTo("user");
        assertThat(resolved.password()).isEqualTo("secret");
    }

    @Test
    void aPostgresqlAddressFromARenderDashboardIsConvertedToJdbc() {
        DatabaseUrl.Resolved resolved = DatabaseUrl.resolve("STANDBY_DB_URL",
                "postgresql://campusfix:pw123@dpg-abc-a.singapore-postgres.render.com/campusfix_db", null, null);

        assertThat(resolved.jdbcUrl()).isEqualTo("jdbc:postgresql://dpg-abc-a.singapore-postgres.render.com/campusfix_db");
        assertThat(resolved.username()).isEqualTo("campusfix");
        assertThat(resolved.password()).isEqualTo("pw123");
    }

    @Test
    void thePostgresSchemeAliasWorksToo() {
        DatabaseUrl.Resolved resolved = DatabaseUrl.resolve("DB_URL", "postgres://u:p@host/db", "", "");

        assertThat(resolved.jdbcUrl()).isEqualTo("jdbc:postgresql://host/db");
        assertThat(resolved.username()).isEqualTo("u");
        assertThat(resolved.password()).isEqualTo("p");
    }

    @Test
    void thePortAndTheQueryAreKept() {
        DatabaseUrl.Resolved resolved = DatabaseUrl.resolve("DB_URL",
                "postgresql://postgres.abcd:pw@aws-0.pooler.supabase.com:5432/postgres?sslmode=require", null, null);

        assertThat(resolved.jdbcUrl())
                .isEqualTo("jdbc:postgresql://aws-0.pooler.supabase.com:5432/postgres?sslmode=require");
        assertThat(resolved.username()).isEqualTo("postgres.abcd");
    }

    @Test
    void explicitCredentialsWinOverTheOnesInsideTheAddress() {
        DatabaseUrl.Resolved resolved = DatabaseUrl.resolve("DB_URL",
                "postgresql://old-user:old-pw@host/db", "new-user", "new-pw");

        assertThat(resolved.username()).isEqualTo("new-user");
        assertThat(resolved.password()).isEqualTo("new-pw");
    }

    @Test
    void percentEncodedPasswordsAreDecoded() {
        DatabaseUrl.Resolved resolved = DatabaseUrl.resolve("DB_URL", "postgresql://u:p%40ss%23w@host/db", null, null);

        assertThat(resolved.password()).isEqualTo("p@ss#w");
    }

    @Test
    void surroundingSpacesAreIgnored() {
        DatabaseUrl.Resolved resolved = DatabaseUrl.resolve("DB_URL", "  jdbc:postgresql://host/db  ", "u", "p");

        assertThat(resolved.jdbcUrl()).isEqualTo("jdbc:postgresql://host/db");
    }

    @Test
    void anAddressWithAnotherSchemeIsRejectedWithoutRevealingIt() {
        assertThatThrownBy(() -> DatabaseUrl.resolve("DB_URL", "mysql://user:topsecret@host/db", null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("DB_URL")
                .hasMessageContaining("jdbc:postgresql://")
                .hasMessageNotContaining("topsecret");
    }

    @Test
    void aPasswordThatBreaksTheAddressIsRejectedWithoutRevealingIt() {
        assertThatThrownBy(() -> DatabaseUrl.resolve("STANDBY_DB_URL", "postgresql://user:p@ss@host/db", null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("STANDBY_DB_URL")
                .hasMessageNotContaining("p@ss");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void anEmptyAddressIsRejected(String url) {
        assertThatThrownBy(() -> DatabaseUrl.resolve("DB_URL", url, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("DB_URL is empty");
    }
}
