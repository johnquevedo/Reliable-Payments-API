package com.reliablepayments.support;

import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Thin test helper for issuing authenticated HTTP calls against the running app.
 */
public class ApiTestClient {

    /** Plaintext of the demo token seeded by Flyway V4 (only its hash is stored). */
    public static final String DEMO_TOKEN = "rpk_test_demo_secret_5f3a9c1e8b7d4a2f";

    private final TestRestTemplate rest;

    public ApiTestClient(TestRestTemplate rest) {
        this.rest = rest;
    }

    public HttpHeaders authHeaders(String idempotencyKey) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(DEMO_TOKEN);
        if (idempotencyKey != null) {
            headers.set("Idempotency-Key", idempotencyKey);
        }
        return headers;
    }

    public <T> ResponseEntity<T> post(String path, Object body, String idempotencyKey, Class<T> type) {
        return rest.exchange(path, HttpMethod.POST,
                new HttpEntity<>(body, authHeaders(idempotencyKey)), type);
    }

    public <T> ResponseEntity<T> get(String path, Class<T> type) {
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(authHeaders(null)), type);
    }

    public <T> ResponseEntity<T> exchange(String path, HttpMethod method, HttpEntity<?> entity, Class<T> type) {
        return rest.exchange(path, method, entity, type);
    }

    public TestRestTemplate raw() {
        return rest;
    }
}
