package com.reliablepayments;

import com.fasterxml.jackson.databind.JsonNode;
import com.reliablepayments.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The OpenAPI docs must be served and publicly accessible (no bearer token).
 */
class OpenApiIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    @Test
    void apiDocsArePublicAndDescribeTheApi() {
        ResponseEntity<JsonNode> resp = rest.getForEntity("/v3/api-docs", JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody().get("info").get("title").asText()).isEqualTo("Reliable Payments API");
        assertThat(resp.getBody().get("paths").has("/v1/payments")).isTrue();
    }

    @Test
    void healthEndpointIsPublic() {
        ResponseEntity<JsonNode> resp = rest.getForEntity("/actuator/health", JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody().get("status").asText()).isEqualTo("UP");
    }
}
