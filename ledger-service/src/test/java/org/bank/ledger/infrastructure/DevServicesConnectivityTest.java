package org.bank.ledger.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.time.Duration;
import org.hibernate.reactive.mutiny.Mutiny;
import org.junit.jupiter.api.Test;

/**
 * Gate 0 for phase 3a: proves Quarkus Dev Services can start PostgreSQL through
 * Podman (no Docker on this machine — see ~/.testcontainers.properties) before
 * any adapter code depends on it. Throwaway; delete once the real adapter tests
 * exercise the same connection.
 */
@QuarkusTest
class DevServicesConnectivityTest {

    @Inject
    Mutiny.SessionFactory sessionFactory;

    @Test
    void givenAConnectedDatabase_whenStartingTheTest_thenDevServicesProvidesAWorkingSession() {
        Integer result = sessionFactory
                .withSession(session -> session.createNativeQuery("SELECT 1", Integer.class).getSingleResult())
                .await().atMost(Duration.ofSeconds(10));

        assertThat(result).isEqualTo(1);
    }
}
