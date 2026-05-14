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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("QueryNotificationsUseCase — Tests unitarios")
class QueryNotificationsUseCaseImplTest {

    @Mock private NotificationEventRepository repository;

    private QueryNotificationsUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        useCase = new QueryNotificationsUseCaseImpl(repository);
    }

    @Test
    @DisplayName("Retorna lista de notificaciones con filtros aplicados")
    void shouldReturnPagedResults() {
        var event1 = buildEvent("EVT001", "CLIENT001", DeliveryStatus.DELIVERED);
        var event2 = buildEvent("EVT002", "CLIENT001", DeliveryStatus.DELIVERED);

        when(repository.findByClientId("CLIENT001", DeliveryStatus.DELIVERED, null, 0, 20))
                .thenReturn(List.of(event1, event2));

        var results = useCase.query("CLIENT001", DeliveryStatus.DELIVERED, null, 0, 20);

        assertThat(results).hasSize(2);
        assertThat(results).extracting(NotificationEvent::getEventId)
                .containsExactly("EVT001", "EVT002");
        verify(repository, times(1)).findByClientId("CLIENT001", DeliveryStatus.DELIVERED, null, 0, 20);
    }

    @Test
    @DisplayName("Retorna lista vacía cuando no hay notificaciones")
    void shouldReturnEmptyWhenNoResults() {
        when(repository.findByClientId("CLIENT001", null, null, 0, 20))
                .thenReturn(List.of());

        var results = useCase.query("CLIENT001", null, null, 0, 20);

        assertThat(results).isEmpty();
    }

    @Test
    @DisplayName("Retorna el total correcto para paginación")
    void shouldReturnCorrectCount() {
        when(repository.countByClientId("CLIENT001", DeliveryStatus.FAILED, null))
                .thenReturn(5L);

        var total = useCase.count("CLIENT001", DeliveryStatus.FAILED, null);

        assertThat(total).isEqualTo(5L);
    }

    // ── Helper ──

    private NotificationEvent buildEvent(String eventId, String clientId, DeliveryStatus status) {
        return NotificationEvent.builder()
                .id("id-" + eventId)
                .eventId(eventId)
                .clientId(clientId)
                .eventType("credit_transfer")
                .content("Test")
                .status(status)
                .build();
    }
}
