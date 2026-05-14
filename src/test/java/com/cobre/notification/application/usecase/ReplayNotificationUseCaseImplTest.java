package com.cobre.notification.application.usecase;

import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.domain.model.NotificationEvent;
import com.cobre.notification.domain.port.out.EventPublisherPort;
import com.cobre.notification.domain.port.out.NotificationEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReplayNotificationUseCase — Tests unitarios")
class ReplayNotificationUseCaseImplTest {

    @Mock private NotificationEventRepository repository;
    @Mock private EventPublisherPort eventPublisher;

    private ReplayNotificationUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        useCase = new ReplayNotificationUseCaseImpl(repository, eventPublisher);
    }

    @Test
    @DisplayName("Lanza NotificationNotFoundException cuando el evento no existe")
    void shouldThrowNotFoundWhenNotExists() {
        when(repository.findByIdAndClientId("abc-123", "CLIENT001"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.replay("abc-123", "CLIENT001"))
                .isInstanceOf(ReplayNotificationUseCaseImpl.NotificationNotFoundException.class)
                .hasMessageContaining("abc-123");

        verify(eventPublisher, never()).publishReplay(any());
    }

    @Test
    @DisplayName("Lanza InvalidStatusForReplayException cuando status no es FAILED")
    void shouldThrowInvalidStatusWhenDelivered() {
        var event = buildEvent("abc-123", "CLIENT001", DeliveryStatus.DELIVERED);
        when(repository.findByIdAndClientId("abc-123", "CLIENT001"))
                .thenReturn(Optional.of(event));

        assertThatThrownBy(() -> useCase.replay("abc-123", "CLIENT001"))
                .isInstanceOf(ReplayNotificationUseCaseImpl.InvalidStatusForReplayException.class)
                .hasMessageContaining("DELIVERED");

        verify(eventPublisher, never()).publishReplay(any());
    }

    @Test
    @DisplayName("Lanza InvalidStatusForReplayException cuando status es PENDING")
    void shouldThrowInvalidStatusWhenPending() {
        var event = buildEvent("abc-123", "CLIENT001", DeliveryStatus.PENDING);
        when(repository.findByIdAndClientId("abc-123", "CLIENT001"))
                .thenReturn(Optional.of(event));

        assertThatThrownBy(() -> useCase.replay("abc-123", "CLIENT001"))
                .isInstanceOf(ReplayNotificationUseCaseImpl.InvalidStatusForReplayException.class);

        verify(eventPublisher, never()).publishReplay(any());
    }

    @Test
    @DisplayName("Publica replay en Kafka cuando status es FAILED")
    void shouldPublishReplayWhenFailed() {
        var event = buildEvent("abc-123", "CLIENT001", DeliveryStatus.FAILED);
        when(repository.findByIdAndClientId("abc-123", "CLIENT001"))
                .thenReturn(Optional.of(event));

        useCase.replay("abc-123", "CLIENT001");

        verify(eventPublisher, times(1)).publishReplay(event);
    }

    // ── Helper ──

    private NotificationEvent buildEvent(String id, String clientId, DeliveryStatus status) {
        return NotificationEvent.builder()
                .id(id)
                .eventId("EVT001")
                .clientId(clientId)
                .eventType("credit_transfer")
                .content("Test content")
                .status(status)
                .build();
    }
}
