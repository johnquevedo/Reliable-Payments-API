package com.reliablepayments.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.reliablepayments.common.Hashing;
import com.reliablepayments.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hardening tests for bearer-token authentication: revoked tokens and disabled
 * merchants must be rejected. Fixtures are inserted directly via JDBC.
 */
class AuthIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    @Autowired
    JdbcTemplate jdbc;

    private ResponseEntity<JsonNode> getWithToken(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return rest.exchange("/v1/payments/" + UUID.randomUUID(),
                HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
    }

    @Test
    void revokedTokenIsRejected() {
        String token = "rpk_test_revoked_" + UUID.randomUUID();
        jdbc.update("""
                INSERT INTO api_token (id, merchant_id, token_hash, token_prefix, status)
                VALUES (?, '00000000-0000-0000-0000-000000000001', ?, 'rpk_test_revoked', 'REVOKED')
                """, UUID.randomUUID(), Hashing.sha256Hex(token));

        ResponseEntity<JsonNode> resp = getWithToken(token);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(resp.getBody().get("code").asText()).isEqualTo("UNAUTHORIZED");
    }

    @Test
    void disabledMerchantIsForbidden() {
        UUID merchantId = UUID.randomUUID();
        String token = "rpk_test_disabled_" + UUID.randomUUID();
        jdbc.update("INSERT INTO merchant (id, name, status) VALUES (?, 'Disabled Co', 'DISABLED')", merchantId);
        jdbc.update("""
                INSERT INTO api_token (id, merchant_id, token_hash, token_prefix, status)
                VALUES (?, ?, ?, 'rpk_test_disabled', 'ACTIVE')
                """, UUID.randomUUID(), merchantId, Hashing.sha256Hex(token));

        ResponseEntity<JsonNode> resp = getWithToken(token);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(resp.getBody().get("code").asText()).isEqualTo("MERCHANT_DISABLED");
    }

    @Test
    void malformedAuthorizationHeaderIsRejected() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Token abc123");
        ResponseEntity<JsonNode> resp = rest.exchange("/v1/payments/" + UUID.randomUUID(),
                HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
