package com.reliablepayments;

import org.junit.jupiter.api.Test;
import com.reliablepayments.support.AbstractIntegrationTest;

/**
 * Smoke test: the Spring context boots against real Postgres + Redis and all
 * Flyway migrations apply cleanly.
 */
class ApplicationContextTest extends AbstractIntegrationTest {

    @Test
    void contextLoads() {
    }
}
