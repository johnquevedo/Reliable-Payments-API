package com.reliablepayments.webhook;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Computes HMAC-SHA256 signatures over webhook payloads. To bind the signature
 * to a point in time (and let receivers reject stale/replayed deliveries), the
 * signed string is {@code "<timestamp>.<body>"}, matching the {@code X-Webhook-*}
 * headers the sender attaches. Receivers recompute the HMAC with the shared
 * secret and compare.
 */
@Component
public class WebhookSigner {

    private static final String ALGORITHM = "HmacSHA256";

    private final WebhookProperties properties;

    public WebhookSigner(WebhookProperties properties) {
        this.properties = properties;
    }

    public String sign(long timestampSeconds, String body) {
        return sign(properties.hmacSecret(), timestampSeconds, body);
    }

    public static String sign(String secret, long timestampSeconds, String body) {
        String signedPayload = timestampSeconds + "." + body;
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            byte[] raw = mac.doFinal(signedPayload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(raw);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("Unable to compute webhook signature", e);
        }
    }
}
