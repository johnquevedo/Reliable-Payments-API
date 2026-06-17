package com.reliablepayments.webhook;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSignerTest {

    @Test
    void producesKnownHmacSignature() {
        // Reference value computed independently:
        //   printf '%s' '1700000000.{"hello":"world"}' | openssl dgst -sha256 -hmac 'test-secret'
        String signature = WebhookSigner.sign("test-secret", 1_700_000_000L, "{\"hello\":\"world\"}");
        assertThat(signature)
                .isEqualTo("f85455a1b55ea86f7a15f5f9923d0abc4b888da84ec485f2ff358f427776beca");
    }

    @Test
    void signatureChangesWithSecretAndPayload() {
        String base = WebhookSigner.sign("secret-a", 100L, "body");
        assertThat(base).isNotEqualTo(WebhookSigner.sign("secret-b", 100L, "body"));
        assertThat(base).isNotEqualTo(WebhookSigner.sign("secret-a", 101L, "body"));
        assertThat(base).isNotEqualTo(WebhookSigner.sign("secret-a", 100L, "body2"));
    }
}
