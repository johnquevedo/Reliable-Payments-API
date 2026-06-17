package com.reliablepayments.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.reliablepayments.support.AbstractIntegrationTest;
import com.reliablepayments.support.ApiTestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentApiIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    ApiTestClient api;

    @BeforeEach
    void setUp() {
        api = new ApiTestClient(rest);
    }

    private static Map<String, Object> createBody(long amount) {
        return Map.of("amountMinor", amount, "currency", "USD", "description", "test order");
    }

    private JsonNode createPayment(long amount) {
        ResponseEntity<JsonNode> resp = api.post("/v1/payments", createBody(amount),
                UUID.randomUUID().toString(), JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return resp.getBody();
    }

    @Test
    void createAuthorizesPaymentAndReturnsLocation() {
        ResponseEntity<JsonNode> resp = api.post("/v1/payments", createBody(2500),
                UUID.randomUUID().toString(), JsonNode.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(resp.getHeaders().getLocation()).isNotNull();
        JsonNode body = resp.getBody();
        assertThat(body.get("state").asText()).isEqualTo("AUTHORIZED");
        assertThat(body.get("amountMinor").asLong()).isEqualTo(2500);
        assertThat(body.get("currency").asText()).isEqualTo("USD");
        assertThat(body.get("amountCapturedMinor").asLong()).isZero();
    }

    @Test
    void fullLifecycleCaptureThenPartialThenFullRefund() {
        String id = createPayment(1000).get("id").asText();

        JsonNode captured = api.post("/v1/payments/" + id + "/capture", null, null, JsonNode.class).getBody();
        assertThat(captured.get("state").asText()).isEqualTo("CAPTURED");
        assertThat(captured.get("amountCapturedMinor").asLong()).isEqualTo(1000);

        JsonNode partial = api.post("/v1/payments/" + id + "/refund", Map.of("amountMinor", 400), null, JsonNode.class)
                .getBody();
        assertThat(partial.get("state").asText()).isEqualTo("PARTIALLY_REFUNDED");
        assertThat(partial.get("amountRefundedMinor").asLong()).isEqualTo(400);
        assertThat(partial.get("refundableAmountMinor").asLong()).isEqualTo(600);

        JsonNode full = api.post("/v1/payments/" + id + "/refund", Map.of("amountMinor", 600), null, JsonNode.class)
                .getBody();
        assertThat(full.get("state").asText()).isEqualTo("REFUNDED");
        assertThat(full.get("refundableAmountMinor").asLong()).isZero();
    }

    @Test
    void refundWithoutAmountRefundsFullRemaining() {
        String id = createPayment(800).get("id").asText();
        api.post("/v1/payments/" + id + "/capture", null, null, JsonNode.class);

        JsonNode refunded = api.post("/v1/payments/" + id + "/refund", null, null, JsonNode.class).getBody();
        assertThat(refunded.get("state").asText()).isEqualTo("REFUNDED");
        assertThat(refunded.get("amountRefundedMinor").asLong()).isEqualTo(800);
    }

    @Test
    void cancelFromAuthorizedSucceeds() {
        String id = createPayment(500).get("id").asText();
        JsonNode canceled = api.post("/v1/payments/" + id + "/cancel", null, null, JsonNode.class).getBody();
        assertThat(canceled.get("state").asText()).isEqualTo("CANCELED");
    }

    @Test
    void getReturnsPersistedPayment() {
        String id = createPayment(1234).get("id").asText();
        ResponseEntity<JsonNode> resp = api.get("/v1/payments/" + id, JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody().get("id").asText()).isEqualTo(id);
    }

    @Test
    void getUnknownPaymentReturns404() {
        ResponseEntity<JsonNode> resp = api.get("/v1/payments/" + UUID.randomUUID(), JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(resp.getBody().get("code").asText()).isEqualTo("PAYMENT_NOT_FOUND");
    }

    @Test
    void invalidStateTransitionReturns409() {
        String id = createPayment(700).get("id").asText();
        api.post("/v1/payments/" + id + "/cancel", null, null, JsonNode.class);

        ResponseEntity<JsonNode> resp = api.post("/v1/payments/" + id + "/capture", null, null, JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(resp.getBody().get("code").asText()).isEqualTo("INVALID_STATE_TRANSITION");
    }

    @Test
    void refundExceedingCapturedReturns422() {
        String id = createPayment(1000).get("id").asText();
        api.post("/v1/payments/" + id + "/capture", null, null, JsonNode.class);

        ResponseEntity<JsonNode> resp = api.post("/v1/payments/" + id + "/refund",
                Map.of("amountMinor", 1001), null, JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(resp.getBody().get("code").asText()).isEqualTo("REFUND_EXCEEDS_CAPTURED");
    }

    @Test
    void validationErrorReturns400WithFieldErrors() {
        ResponseEntity<JsonNode> resp = api.post("/v1/payments",
                Map.of("amountMinor", -5, "currency", "US"), UUID.randomUUID().toString(), JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(resp.getBody().get("code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(resp.getBody().get("fieldErrors")).isNotEmpty();
    }

    @Test
    void missingTokenReturns401() {
        HttpHeaders headers = new HttpHeaders();
        ResponseEntity<JsonNode> resp = rest.exchange("/v1/payments/" + UUID.randomUUID(),
                HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(resp.getBody().get("code").asText()).isEqualTo("UNAUTHORIZED");
    }

    @Test
    void invalidTokenReturns401() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("rpk_not_a_real_token");
        ResponseEntity<JsonNode> resp = rest.exchange("/v1/payments/" + UUID.randomUUID(),
                HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void requestIdHeaderIsEchoed() {
        ResponseEntity<JsonNode> resp = api.get("/v1/payments/" + UUID.randomUUID(), JsonNode.class);
        assertThat(resp.getHeaders().getFirst("X-Request-Id")).isNotBlank();
    }
}
