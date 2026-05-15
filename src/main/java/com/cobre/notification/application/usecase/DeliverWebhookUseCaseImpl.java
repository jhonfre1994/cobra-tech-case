package com.cobre.notification.application.usecase;

import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.domain.model.NotificationEvent;
import com.cobre.notification.domain.model.WebhookPayload;
import com.cobre.notification.domain.port.in.DeliverWebhookUseCase;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.cobre.notification.domain.port.out.ClientSubscriptionRepository;
import com.cobre.notification.domain.port.out.ClientValidationPort;
import com.cobre.notification.domain.port.out.EventPublisherPort;
import com.cobre.notification.domain.port.out.NotificationEventRepository;
import com.cobre.notification.domain.port.out.WebhookClientPort;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeliverWebhookUseCaseImpl implements DeliverWebhookUseCase {

    private static final int MAX_ATTEMPTS = 5;
    private static final long BASE_WAIT_MS = 1000L;

    private final NotificationEventRepository notificationRepo;
    private final ClientSubscriptionRepository subscriptionRepo;
    private final WebhookClientPort webhookClient;
    private final ClientValidationPort clientValidation;
    private final EventPublisherPort eventPublisher;
    private final MeterRegistry meterRegistry;
    private final ObjectMapper objectMapper;

    @Value("${webhook.url}")
    private String webhookUrl;

    @Override
    public void deliver(NotificationEvent event) {
        log.info("Iniciando entrega — eventId={} clientId={} eventType={} isReplay={}",
                event.getEventId(), event.getClientId(), event.getEventType(), event.isReplay());

        var existing = notificationRepo.findByEventId(event.getEventId());

        if (existing.isPresent()) {
            var found = existing.get();

            if (found.isDelivered()) {
                log.info("Evento ya entregado — eventId={} descartado", event.getEventId());
                return;
            }

            if (found.isFailed() && !event.isReplay()) {
                log.info("Evento en estado FAILED — eventId={} esperando replay manual", event.getEventId());
                return;
            }

            if (found.isFailed() && event.isReplay()) {
                log.info("Replay solicitado — eventId={} reseteando a PENDING", event.getEventId());
                var reset = notificationRepo.save(found.resetForReplay());
                executeDelivery(reset);
                return;
            }

            if (found.isPending()) {
                log.warn("Evento en PENDING — eventId={} servicio se reinicio, retomando entrega", event.getEventId());
                executeDelivery(found);
                return;
            }
        }

        if (!clientValidation.isActiveClient(event.getClientId())) {
            log.info("Cliente inactivo o no existe — clientId={} eventId={} descartado",
                    event.getClientId(), event.getEventId());
            return;
        }

        if (!subscriptionRepo.isSubscribed(event.getClientId(), event.getEventType())) {
            log.info("Sin suscripcion activa — clientId={} eventType={} eventId={} descartado",
                    event.getClientId(), event.getEventType(), event.getEventId());
            return;
        }

        var pending = event.toBuilder()
                .status(DeliveryStatus.PENDING)
                .retryCount(0)
                .failureReason(null)
                .replay(false)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        var saved = notificationRepo.save(pending);
        log.info("Notificacion creada — id={} eventId={} status=PENDING", saved.getId(), saved.getEventId());

        executeDelivery(saved);
    }

    private void executeDelivery(NotificationEvent event) {
        int attempt = 0;
        String enrichedPayload = buildPayload(event);

        while (attempt < MAX_ATTEMPTS) {
            log.info("Intentando entrega — eventId={} intento={}/{} webhookUrl={}",
                    event.getEventId(), attempt + 1, MAX_ATTEMPTS, webhookUrl);

            long startMs = System.currentTimeMillis();
            var result = webhookClient.send(webhookUrl, enrichedPayload);
            long durationMs = System.currentTimeMillis() - startMs;

            meterRegistry.timer("webhook.response.latency")
                    .record(durationMs, TimeUnit.MILLISECONDS);

            if (result.success()) {
                var delivered = notificationRepo.save(event.markAsDelivered(attempt, result.statusCode(), result.responseBody()));
                meterRegistry.counter("notifications.delivered.total").increment();
                log.info("Entrega exitosa — eventId={} clientId={} statusCode={} intento={} duracionMs={}",
                        delivered.getEventId(), delivered.getClientId(), result.statusCode(), attempt + 1, durationMs);
                return;
            }

            if (!result.isRecoverable()) {
                var failed = notificationRepo.save(event.markAsFailed(attempt, result.statusCode(), result.errorMessage(), result.responseBody()));
                eventPublisher.publishToDlq(failed);
                meterRegistry.counter("notifications.failed.total").increment();
                meterRegistry.counter("notifications.dlq.total").increment();
                log.error("Error no recuperable — eventId={} clientId={} statusCode={} motivo={} publicado en DLQ",
                        failed.getEventId(), failed.getClientId(), result.statusCode(), result.errorMessage());
                return;
            }

            attempt++;
            meterRegistry.summary("notifications.retry.count").record(attempt);

            if (attempt < MAX_ATTEMPTS) {
                long waitMs = result.hasRetryAfter()
                        ? result.retryAfterSeconds() * 1000
                        : calculateBackoff(attempt);

                log.warn("Error recuperable — eventId={} statusCode={} esperando {}ms para intento {} (retryAfter={})",
                        event.getEventId(), result.statusCode(), waitMs, attempt + 1, result.hasRetryAfter());
                sleep(waitMs);
            }
        }

        var failed = notificationRepo.save(event.markAsFailed(MAX_ATTEMPTS, 0, "Max reintentos agotados", null));
        eventPublisher.publishToDlq(failed);
        meterRegistry.counter("notifications.failed.total").increment();
        meterRegistry.counter("notifications.dlq.total").increment();
        log.error("Reintentos agotados — eventId={} clientId={} intentos={} publicado en DLQ",
                failed.getEventId(), failed.getClientId(), MAX_ATTEMPTS);
    }

    private long calculateBackoff(int attempt) {
        long backoff = BASE_WAIT_MS * (long) Math.pow(2, attempt - 1);
        long jitter = (long) (Math.random() * 500);
        return backoff + jitter;
    }

    private String buildPayload(NotificationEvent event) {
        try {
            return objectMapper.writeValueAsString(WebhookPayload.from(event));
        } catch (JsonProcessingException e) {
            log.warn("Error serializando payload enriquecido, usando content original — eventId={}", event.getEventId());
            return event.getContent();
        }
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Reintento interrumpido");
        }
    }
}
