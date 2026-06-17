package com.reliablepayments.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.reliablepayments.support.AbstractIntegrationTest;
import com.reliablepayments.support.ApiTestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises the FAILED lifecycle by configuring the simulated processor to
 * decline a sentinel amount. This proves FAILED is reachable through the real
 * stack, not just asserted in a unit test.
 */
@TestPropertySource(properties = "app.processor.decline-amount-minor=66613")
class PaymentDeclineIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    ApiTestClient api;

    @BeforeEach
    void setUp() {
        api = new ApiTestClient(rest);
    }

    @Test
    void declinedAmountProducesFailedPayment() {
        ResponseEntity<JsonNode> resp = api.post("/v1/payments",
                Map.of("amountMinor", 66613, "currency", "USD"), UUID.randomUUID().toString(), JsonNode.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        JsonNode body = resp.getBody();
        assertThat(body.get("state").asText()).isEqualTo("FAILED");
        assertThat(body.get("failureReason").asText()).isEqualTo("simulated_decline");
    }

    @Test
    void capturingFailedPaymentReturns409() {
        String id = api.post("/v1/payments", Map.of("amountMinor", 66613, "currency", "USD"),
                UUID.randomUUID().toString(), JsonNode.class).getBody().get("id").asText();

        ResponseEntity<JsonNode> resp = api.post("/v1/payments/" + id + "/capture", null, null, JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(resp.getBody().get("code").asText()).isEqualTo("INVALID_STATE_TRANSITION");
    }
}
