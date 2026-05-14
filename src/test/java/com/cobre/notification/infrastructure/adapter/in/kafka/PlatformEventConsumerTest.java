package com.cobre.notification.infrastructure.adapter.in.kafka;

import com.cobre.notification.domain.model.NotificationEvent;
import com.cobre.notification.domain.port.in.DeliverWebhookUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("PlatformEventConsumer — Tests unitarios")
class PlatformEventConsumerTest {

    @Mock private DeliverWebhookUseCase deliverWebhookUseCase;
    @Mock private Acknowledgment acknowledgment;

    private PlatformEventConsumer consumer;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.findAndRegisterModules();
        consumer = new PlatformEventConsumer(deliverWebhookUseCase, objectMapper);
    }

    @Test
    @DisplayName("Procesa evento válido y hace ack del offset")
    void shouldProcessValidEventAndAck() throws Exception {
        var payload = """
                {
                  "event_id": "EVT001",
                  "event_type": "credit_transfer",
                  "client_id": "CLIENT001",
                  "content": "Bank transfer for $100"
                }
                """;
        var record = buildRecord(payload);

        consumer.consume(record, acknowledgment);

        var captor = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(deliverWebhookUseCase, times(1)).deliver(captor.capture());
        verify(acknowledgment, times(1)).acknowledge();

        assertThat(captor.getValue().getEventId()).isEqualTo("EVT001");
        assertThat(captor.getValue().getClientId()).isEqualTo("CLIENT001");
        assertThat(captor.getValue().isReplay()).isFalse();
    }

    @Test
    @DisplayName("Descarta evento sin eventId y hace ack")
    void shouldDiscardEventWithoutEventId() throws Exception {
        var payload = """
                {
                  "event_type": "credit_transfer",
                  "client_id": "CLIENT001"
                }
                """;
        var record = buildRecord(payload);

        consumer.consume(record, acknowledgment);

        verify(deliverWebhookUseCase, never()).deliver(any());
        verify(acknowledgment, times(1)).acknowledge();
    }

    @Test
    @DisplayName("Descarta evento sin clientId y hace ack")
    void shouldDiscardEventWithoutClientId() throws Exception {
        var payload = """
                {
                  "event_id": "EVT001",
                  "event_type": "credit_transfer"
                }
                """;
        var record = buildRecord(payload);

        consumer.consume(record, acknowledgment);

        verify(deliverWebhookUseCase, never()).deliver(any());
        verify(acknowledgment, times(1)).acknowledge();
    }

    @Test
    @DisplayName("Procesa evento de replay con isReplay=true")
    void shouldProcessReplayEvent() throws Exception {
        var payload = """
                {
                  "eventId": "EVT001",
                  "eventType": "credit_transfer",
                  "clientId": "CLIENT001",
                  "content": "Bank transfer for $100",
                  "replay": true
                }
                """;
        var record = buildRecord(payload);

        consumer.consume(record, acknowledgment);

        var captor = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(deliverWebhookUseCase, times(1)).deliver(captor.capture());
        verify(acknowledgment, times(1)).acknowledge();

        assertThat(captor.getValue().isReplay()).isTrue();
        assertThat(captor.getValue().getEventId()).isEqualTo("EVT001");
    }

    @Test
    @DisplayName("No hace ack cuando ocurre un error de procesamiento")
    void shouldNotAckOnProcessingError() throws Exception {
        var payload = """
                {
                  "event_id": "EVT001",
                  "client_id": "CLIENT001"
                }
                """;
        var record = buildRecord(payload);

        doThrow(new RuntimeException("Error de procesamiento"))
                .when(deliverWebhookUseCase).deliver(any());

        consumer.consume(record, acknowledgment);

        verify(acknowledgment, never()).acknowledge();
    }

    @Test
    @DisplayName("No hace ack cuando el payload JSON es inválido")
    void shouldNotAckOnInvalidJson() {
        var record = buildRecord("esto no es json {{{");

        consumer.consume(record, acknowledgment);

        verify(deliverWebhookUseCase, never()).deliver(any());
        verify(acknowledgment, never()).acknowledge();
    }

    // ── Helper ──

    private ConsumerRecord<String, String> buildRecord(String value) {
        return new ConsumerRecord<>("platform.events", 0, 0L, "CLIENT001", value);
    }
}
