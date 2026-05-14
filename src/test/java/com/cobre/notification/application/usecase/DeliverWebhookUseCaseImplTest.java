package com.cobre.notification.application.usecase;

import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.domain.model.NotificationEvent;
import com.cobre.notification.domain.port.out.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("DeliverWebhookUseCase — Tests unitarios")
class DeliverWebhookUseCaseImplTest {

    @Mock private NotificationEventRepository notificationRepo;
    @Mock private ClientSubscriptionRepository subscriptionRepo;
    @Mock private WebhookClientPort webhookClient;
    @Mock private ClientValidationPort clientValidation;
    @Mock private EventPublisherPort eventPublisher;

    private MeterRegistry meterRegistry;
    private ObjectMapper objectMapper;
    private DeliverWebhookUseCaseImpl useCase;

    private static final String WEBHOOK_URL = "https://test.webhook.url";

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        objectMapper = new ObjectMapper();
        objectMapper.findAndRegisterModules();

        useCase = new DeliverWebhookUseCaseImpl(
                notificationRepo, subscriptionRepo, webhookClient,
                clientValidation, eventPublisher, meterRegistry, objectMapper
        );
        ReflectionTestUtils.setField(useCase, "webhookUrl", WEBHOOK_URL);
    }

    // ── Idempotency check ──

    @Test
    @DisplayName("Descarta evento cuando ya fue entregado (DELIVERED)")
    void shouldDiscardWhenAlreadyDelivered() {
        var event = buildEvent("EVT001", "CLIENT001");
        var existing = event.withStatus(DeliveryStatus.DELIVERED);

        when(notificationRepo.findByEventId("EVT001")).thenReturn(Optional.of(existing));

        useCase.deliver(event);

        verify(webhookClient, never()).send(any(), any());
        verify(notificationRepo, never()).save(any());
    }

    @Test
    @DisplayName("Descarta evento FAILED cuando no es replay")
    void shouldDiscardWhenFailedAndNotReplay() {
        var event = buildEvent("EVT001", "CLIENT001");
        var existing = event.withStatus(DeliveryStatus.FAILED);

        when(notificationRepo.findByEventId("EVT001")).thenReturn(Optional.of(existing));

        useCase.deliver(event);

        verify(webhookClient, never()).send(any(), any());
    }

    @Test
    @DisplayName("Retoma entrega cuando evento está en PENDING (servicio reiniciado)")
    void shouldResumePendingEvent() {
        var event = buildEvent("EVT001", "CLIENT001");
        var pending = event.withStatus(DeliveryStatus.PENDING);

        when(notificationRepo.findByEventId("EVT001")).thenReturn(Optional.of(pending));
        when(webhookClient.send(eq(WEBHOOK_URL), any()))
                .thenReturn(WebhookClientPort.WebhookResult.success(200, "OK"));
        when(notificationRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        useCase.deliver(event);

        verify(webhookClient, times(1)).send(eq(WEBHOOK_URL), any());
        verify(notificationRepo, times(1)).save(any());
    }

    @Test
    @DisplayName("Resetea y reintenta cuando evento FAILED con isReplay=true")
    void shouldResetAndDeliverOnReplay() {
        var event = buildEvent("EVT001", "CLIENT001").toBuilder().replay(true).build();
        var failed = event.withStatus(DeliveryStatus.FAILED);
        var reset = failed.resetForReplay();

        when(notificationRepo.findByEventId("EVT001")).thenReturn(Optional.of(failed));
        when(notificationRepo.save(any())).thenReturn(reset);
        when(webhookClient.send(eq(WEBHOOK_URL), any()))
                .thenReturn(WebhookClientPort.WebhookResult.success(200, "OK"));

        useCase.deliver(event);

        verify(notificationRepo, atLeastOnce()).save(any());
        verify(webhookClient, times(1)).send(eq(WEBHOOK_URL), any());
    }

    // ── Validaciones ──

    @Test
    @DisplayName("Descarta evento cuando cliente no existe o está inactivo")
    void shouldDiscardWhenClientInactive() {
        var event = buildEvent("EVT001", "CLIENT001");

        when(notificationRepo.findByEventId("EVT001")).thenReturn(Optional.empty());
        when(clientValidation.isActiveClient("CLIENT001")).thenReturn(false);

        useCase.deliver(event);

        verify(webhookClient, never()).send(any(), any());
        verify(notificationRepo, never()).save(any());
    }

    @Test
    @DisplayName("Descarta evento cuando cliente no tiene suscripción para el eventType")
    void shouldDiscardWhenNotSubscribed() {
        var event = buildEvent("EVT001", "CLIENT001");

        when(notificationRepo.findByEventId("EVT001")).thenReturn(Optional.empty());
        when(clientValidation.isActiveClient("CLIENT001")).thenReturn(true);
        when(subscriptionRepo.isSubscribed("CLIENT001", "credit_transfer")).thenReturn(false);

        useCase.deliver(event);

        verify(webhookClient, never()).send(any(), any());
        verify(notificationRepo, never()).save(any());
    }

    // ── Entrega al webhook ──

    @Test
    @DisplayName("Entrega exitosa — 2xx actualiza status a DELIVERED")
    void shouldDeliverSuccessfully() {
        var event = buildEvent("EVT001", "CLIENT001");

        when(notificationRepo.findByEventId("EVT001")).thenReturn(Optional.empty());
        when(clientValidation.isActiveClient("CLIENT001")).thenReturn(true);
        when(subscriptionRepo.isSubscribed("CLIENT001", "credit_transfer")).thenReturn(true);
        when(notificationRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(webhookClient.send(eq(WEBHOOK_URL), any()))
                .thenReturn(WebhookClientPort.WebhookResult.success(200, "{\"status\":\"ok\"}"));

        useCase.deliver(event);

        verify(webhookClient, times(1)).send(eq(WEBHOOK_URL), any());
        verify(notificationRepo, times(2)).save(argThat(e ->
                e.getStatus() == DeliveryStatus.PENDING || e.getStatus() == DeliveryStatus.DELIVERED));
    }

    @Test
    @DisplayName("Error 4xx — va directo a FAILED y DLQ sin reintentos")
    void shouldFailImmediatelyOn4xx() {
        var event = buildEvent("EVT001", "CLIENT001");

        when(notificationRepo.findByEventId("EVT001")).thenReturn(Optional.empty());
        when(clientValidation.isActiveClient("CLIENT001")).thenReturn(true);
        when(subscriptionRepo.isSubscribed("CLIENT001", "credit_transfer")).thenReturn(true);
        when(notificationRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(webhookClient.send(eq(WEBHOOK_URL), any()))
                .thenReturn(WebhookClientPort.WebhookResult.failure(400, "Bad Request", "{\"error\":\"invalid\"}", null));

        useCase.deliver(event);

        verify(webhookClient, times(1)).send(any(), any());
        verify(eventPublisher, times(1)).publishToDlq(any());
    }

    @Test
    @DisplayName("Error 5xx luego 2xx — entrega exitosa en reintento")
    void shouldRetryAndDeliverOn5xx() {
        var event = buildEvent("EVT001", "CLIENT001");

        when(notificationRepo.findByEventId("EVT001")).thenReturn(Optional.empty());
        when(clientValidation.isActiveClient("CLIENT001")).thenReturn(true);
        when(subscriptionRepo.isSubscribed("CLIENT001", "credit_transfer")).thenReturn(true);
        when(notificationRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(webhookClient.send(eq(WEBHOOK_URL), any()))
                .thenReturn(WebhookClientPort.WebhookResult.failure(500, "Server Error", null, null))
                .thenReturn(WebhookClientPort.WebhookResult.success(200, "OK"));

        useCase.deliver(event);

        verify(webhookClient, times(2)).send(any(), any());
        verify(eventPublisher, never()).publishToDlq(any());
    }

    @Test
    @DisplayName("5xx en todos los reintentos — FAILED y publicado en DLQ")
    void shouldFailAfterMaxRetries() {
        var event = buildEvent("EVT001", "CLIENT001");

        when(notificationRepo.findByEventId("EVT001")).thenReturn(Optional.empty());
        when(clientValidation.isActiveClient("CLIENT001")).thenReturn(true);
        when(subscriptionRepo.isSubscribed("CLIENT001", "credit_transfer")).thenReturn(true);
        when(notificationRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(webhookClient.send(eq(WEBHOOK_URL), any()))
                .thenReturn(WebhookClientPort.WebhookResult.failure(500, "Server Error", null, null));

        useCase.deliver(event);

        verify(webhookClient, times(5)).send(any(), any());
        verify(eventPublisher, times(1)).publishToDlq(any());
    }

    // ── Helper ──

    private NotificationEvent buildEvent(String eventId, String clientId) {
        return NotificationEvent.builder()
                .eventId(eventId)
                .clientId(clientId)
                .eventType("credit_transfer")
                .content("Test payment")
                .build();
    }
}
