package com.reliablepayments.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.reliablepayments.support.AbstractIntegrationTest;
import com.reliablepayments.support.ApiTestClient;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end webhook delivery against a real local HTTP receiver: verifies the
 * transactional outbox emits an event, the delivery is HMAC-signed, retries
 * happen with backoff, and delivery exhausts after the attempt limit.
 */
@TestPropertySource(properties = {
        "app.webhook.enabled=true",
        "app.webhook.base-backoff-seconds=0",   // immediate retries for a deterministic test
        "app.webhook.max-attempts=3",
        "app.webhook.poll-interval-ms=600000",  // disable the scheduled poller during the test
        "app.webhook.hmac-secret=test-webhook-secret"
})
class WebhookDeliveryIntegrationTest extends AbstractIntegrationTest {

    private static final String SECRET = "test-webhook-secret";
    private static final String DEMO_MERCHANT_ID = "00000000-0000-0000-0000-000000000001";

    @Autowired
    TestRestTemplate rest;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    WebhookDeliveryService deliveryService;

    @Autowired
    WebhookEventRepository eventRepo;

    @Autowired
    WebhookAttemptRepository attemptRepo;

    ApiTestClient api;
    HttpServer server;
    final ConcurrentLinkedQueue<Integer> responseCodes = new ConcurrentLinkedQueue<>();
    final List<RecordedRequest> received = new CopyOnWriteArrayList<>();

    record RecordedRequest(String body, String signature, String timestamp, String eventType, String webhookId) {
    }

    @BeforeEach
    void setUp() throws IOException {
        api = new ApiTestClient(rest);
        // Isolate: only this class produces webhook rows (others run with webhooks off).
        jdbc.update("DELETE FROM webhook_attempt");
        jdbc.update("DELETE FROM webhook_event");

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hook", exchange -> {
            byte[] bodyBytes;
            try (InputStream is = exchange.getRequestBody()) {
                bodyBytes = is.readAllBytes();
            }
            received.add(new RecordedRequest(
                    new String(bodyBytes, StandardCharsets.UTF_8),
                    exchange.getRequestHeaders().getFirst("X-Webhook-Signature"),
                    exchange.getRequestHeaders().getFirst("X-Webhook-Timestamp"),
                    exchange.getRequestHeaders().getFirst("X-Webhook-Event"),
                    exchange.getRequestHeaders().getFirst("X-Webhook-Id")));
            Integer code = responseCodes.poll();
            int status = code != null ? code : 200;
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();

        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/hook";
        jdbc.update("UPDATE merchant SET webhook_url = ? WHERE id = ?::uuid", url, DEMO_MERCHANT_ID);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private UUID createPaymentAndGetEventId() {
        api.post("/v1/payments", Map.of("amountMinor", 1000, "currency", "USD"),
                UUID.randomUUID().toString(), JsonNode.class);
        List<WebhookEvent> events = eventRepo.findAll();
        assertThat(events).hasSize(1);
        return events.get(0).getId();
    }

    @Test
    void deliversSignedPayloadAndMarksDelivered() {
        UUID eventId = createPaymentAndGetEventId();

        int delivered = deliveryService.deliverDueBatch();
        assertThat(delivered).isEqualTo(1);

        assertThat(received).hasSize(1);
        RecordedRequest req = received.get(0);
        assertThat(req.eventType()).isEqualTo("payment.authorized");
        assertThat(req.webhookId()).isEqualTo(eventId.toString());

        // Signature must verify against the shared secret.
        String expected = "sha256=" + WebhookSigner.sign(SECRET, Long.parseLong(req.timestamp()), req.body());
        assertThat(req.signature()).isEqualTo(expected);

        WebhookEvent event = eventRepo.findById(eventId).orElseThrow();
        assertThat(event.getStatus()).isEqualTo(WebhookEvent.Status.DELIVERED);
        assertThat(event.getDeliveredAt()).isNotNull();
        assertThat(attemptRepo.findByEventIdOrderByAttemptNoAsc(eventId))
                .singleElement()
                .satisfies(a -> assertThat(a.getOutcome()).isEqualTo(WebhookAttempt.Outcome.DELIVERED));
    }

    @Test
    void retriesAfterFailureThenSucceeds() {
        responseCodes.add(500); // first attempt fails
        responseCodes.add(200); // second attempt succeeds
        UUID eventId = createPaymentAndGetEventId();

        assertThat(deliveryService.deliverDueBatch()).isZero();   // first attempt: 500
        WebhookEvent afterFirst = eventRepo.findById(eventId).orElseThrow();
        assertThat(afterFirst.getStatus()).isEqualTo(WebhookEvent.Status.PENDING);
        assertThat(afterFirst.getAttemptCount()).isEqualTo(1);

        assertThat(deliveryService.deliverDueBatch()).isEqualTo(1); // second attempt: 200
        WebhookEvent afterSecond = eventRepo.findById(eventId).orElseThrow();
        assertThat(afterSecond.getStatus()).isEqualTo(WebhookEvent.Status.DELIVERED);

        List<WebhookAttempt> attempts = attemptRepo.findByEventIdOrderByAttemptNoAsc(eventId);
        assertThat(attempts).hasSize(2);
        assertThat(attempts.get(0).getOutcome()).isEqualTo(WebhookAttempt.Outcome.FAILED);
        assertThat(attempts.get(1).getOutcome()).isEqualTo(WebhookAttempt.Outcome.DELIVERED);
    }

    @Test
    void exhaustsAfterMaxAttempts() {
        responseCodes.add(500);
        responseCodes.add(500);
        responseCodes.add(500);
        UUID eventId = createPaymentAndGetEventId();

        deliveryService.deliverDueBatch();
        deliveryService.deliverDueBatch();
        deliveryService.deliverDueBatch();

        WebhookEvent event = eventRepo.findById(eventId).orElseThrow();
        assertThat(event.getStatus()).isEqualTo(WebhookEvent.Status.EXHAUSTED);
        assertThat(event.getAttemptCount()).isEqualTo(3);
        assertThat(attemptRepo.findByEventIdOrderByAttemptNoAsc(eventId))
                .hasSize(3)
                .allSatisfy(a -> assertThat(a.getOutcome()).isEqualTo(WebhookAttempt.Outcome.FAILED));
    }
}
