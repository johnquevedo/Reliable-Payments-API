package com.reliablepayments.idempotency;

import com.fasterxml.jackson.databind.JsonNode;
import com.reliablepayments.support.AbstractIntegrationTest;
import com.reliablepayments.support.ApiTestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    ApiTestClient api;

    @BeforeEach
    void setUp() {
        api = new ApiTestClient(rest);
    }

    private static Map<String, Object> body(long amount) {
        return Map.of("amountMinor", amount, "currency", "USD", "description", "idem test");
    }

    @Test
    void missingIdempotencyKeyOnCreateReturns400() {
        ResponseEntity<JsonNode> resp = api.post("/v1/payments", body(1000), null, JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(resp.getBody().get("code").asText()).isEqualTo("IDEMPOTENCY_KEY_REQUIRED");
    }

    @Test
    void duplicateCreateReplaysSameResponse() {
        String key = UUID.randomUUID().toString();
        ResponseEntity<JsonNode> first = api.post("/v1/payments", body(1500), key, JsonNode.class);
        ResponseEntity<JsonNode> second = api.post("/v1/payments", body(1500), key, JsonNode.class);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        // Same payment id returned both times: the retry did not create a new payment.
        assertThat(second.getBody().get("id").asText()).isEqualTo(first.getBody().get("id").asText());
    }

    @Test
    void sameKeyWithDifferentBodyReturns422() {
        String key = UUID.randomUUID().toString();
        ResponseEntity<JsonNode> first = api.post("/v1/payments", body(1500), key, JsonNode.class);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<JsonNode> conflicting = api.post("/v1/payments", body(9999), key, JsonNode.class);
        assertThat(conflicting.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(conflicting.getBody().get("code").asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
    }

    /**
     * The core concurrency guarantee: many simultaneous requests with the same
     * idempotency key must result in exactly one payment. Losers see either a
     * 409 (in progress) or a replay of the winner's response — never a new payment.
     */
    @Test
    void concurrentRequestsWithSameKeyCreateExactlyOnePayment() throws Exception {
        int threads = 16;
        String key = UUID.randomUUID().toString();
        Map<String, Object> payload = body(2750);

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);

        List<Callable<ResponseEntity<JsonNode>>> tasks = IntStream.range(0, threads)
                .<Callable<ResponseEntity<JsonNode>>>mapToObj(i -> () -> {
                    ready.countDown();
                    go.await();
                    return api.post("/v1/payments", payload, key, JsonNode.class);
                })
                .toList();

        List<Future<ResponseEntity<JsonNode>>> futures = tasks.stream().map(pool::submit).toList();
        ready.await(10, TimeUnit.SECONDS);
        go.countDown();

        List<ResponseEntity<JsonNode>> responses = futures.stream().map(f -> {
            try {
                return f.get(30, TimeUnit.SECONDS);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).toList();
        pool.shutdownNow();

        // Every 2xx response must reference the same single payment id.
        Set<String> successIds = responses.stream()
                .filter(r -> r.getStatusCode().is2xxSuccessful())
                .map(r -> r.getBody().get("id").asText())
                .collect(Collectors.toSet());

        // Non-2xx responses, if any, must be 409 REQUEST_IN_PROGRESS.
        List<HttpStatus> nonSuccess = responses.stream()
                .map(r -> HttpStatus.valueOf(r.getStatusCode().value()))
                .filter(s -> !s.is2xxSuccessful())
                .toList();

        assertThat(successIds).hasSize(1);
        assertThat(nonSuccess).allSatisfy(s -> assertThat(s).isEqualTo(HttpStatus.CONFLICT));
        assertThat(responses.stream().filter(r -> r.getStatusCode().is2xxSuccessful())).isNotEmpty();
    }
}
