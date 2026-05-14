package com.cobre.notification.application.usecase;

import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.domain.model.NotificationEvent;
import com.cobre.notification.domain.port.out.NotificationEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("GetNotificationUseCase — Tests unitarios")
class GetNotificationUseCaseImplTest {

    @Mock private NotificationEventRepository repository;

    private GetNotificationUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        useCase = new GetNotificationUseCaseImpl(repository);
    }

    @Test
    @DisplayName("Retorna el evento cuando existe y pertenece al cliente")
    void shouldReturnEventWhenFoundAndBelongsToClient() {
        var event = buildEvent("abc-123", "CLIENT001");
        when(repository.findByIdAndClientId("abc-123", "CLIENT001"))
                .thenReturn(Optional.of(event));

        var result = useCase.getByIdAndClientId("abc-123", "CLIENT001");

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo("abc-123");
        assertThat(result.get().getClientId()).isEqualTo("CLIENT001");
    }

    @Test
    @DisplayName("Retorna vacío cuando el evento no existe")
    void shouldReturnEmptyWhenNotFound() {
        when(repository.findByIdAndClientId("abc-123", "CLIENT001"))
                .thenReturn(Optional.empty());

        var result = useCase.getByIdAndClientId("abc-123", "CLIENT001");

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Retorna vacío cuando el evento no pertenece al cliente — protección BOLA")
    void shouldReturnEmptyWhenEventBelongsToAnotherClient() {
        when(repository.findByIdAndClientId("abc-123", "CLIENT002"))
                .thenReturn(Optional.empty());

        var result = useCase.getByIdAndClientId("abc-123", "CLIENT002");

        assertThat(result).isEmpty();
        verify(repository, times(1)).findByIdAndClientId("abc-123", "CLIENT002");
    }

    private NotificationEvent buildEvent(String id, String clientId) {
        return NotificationEvent.builder()
                .id(id)
                .eventId("EVT001")
                .clientId(clientId)
                .eventType("credit_transfer")
                .content("Test")
                .status(DeliveryStatus.DELIVERED)
                .build();
    }
}
