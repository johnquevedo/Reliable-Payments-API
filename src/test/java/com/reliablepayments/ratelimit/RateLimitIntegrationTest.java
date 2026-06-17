package com.reliablepayments.ratelimit;

import com.fasterxml.jackson.databind.JsonNode;
import com.reliablepayments.support.AbstractIntegrationTest;
import com.reliablepayments.support.ApiTestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the per-merchant Redis rate limiter against a deliberately tiny limit.
 */
@TestPropertySource(properties = {
        "app.rate-limit.enabled=true",
        "app.rate-limit.requests-per-window=3",
        "app.rate-limit.window-seconds=60"
})
class RateLimitIntegrationTest extends AbstractIntegrationTest {

    private static final String DEMO_MERCHANT_ID = "00000000-0000-0000-0000-000000000001";

    @Autowired
    TestRestTemplate rest;

    @Autowired
    StringRedisTemplate redis;

    ApiTestClient api;

    @BeforeEach
    void setUp() {
        api = new ApiTestClient(rest);
        // Isolate from other test classes that share the Redis container.
        redis.delete("ratelimit:" + DEMO_MERCHANT_ID);
    }

    @Test
    void allowsUpToLimitThenReturns429() {
        for (int i = 1; i <= 3; i++) {
            ResponseEntity<JsonNode> resp = api.get("/v1/payments/" + UUID.randomUUID(), JsonNode.class);
            // Unknown id -> 404, but the request still counts toward the limit.
            assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(resp.getHeaders().getFirst("X-RateLimit-Limit")).isEqualTo("3");
        }

        ResponseEntity<JsonNode> limited = api.get("/v1/payments/" + UUID.randomUUID(), JsonNode.class);
        assertThat(limited.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(limited.getBody().get("code").asText()).isEqualTo("RATE_LIMITED");
        assertThat(limited.getHeaders().getFirst("Retry-After")).isNotNull();
    }

    @Test
    void rateLimitHeadersReflectRemaining() {
        ResponseEntity<JsonNode> first = api.get("/v1/payments/" + UUID.randomUUID(), JsonNode.class);
        assertThat(first.getHeaders().getFirst("X-RateLimit-Remaining")).isEqualTo("2");
    }
}
