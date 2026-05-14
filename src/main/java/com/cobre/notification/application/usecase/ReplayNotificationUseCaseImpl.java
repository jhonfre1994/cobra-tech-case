package com.cobre.notification.application.usecase;

import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.domain.port.in.ReplayNotificationUseCase;
import com.cobre.notification.domain.port.out.EventPublisherPort;
import com.cobre.notification.domain.port.out.NotificationEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReplayNotificationUseCaseImpl implements ReplayNotificationUseCase {

    private final NotificationEventRepository repository;
    private final EventPublisherPort eventPublisher;

    @Override
    public void replay(String id, String clientId) {
        log.info("Replay solicitado — id={} clientId={}", id, clientId);

        var event = repository.findByIdAndClientId(id, clientId)
                .orElseThrow(() -> {
                    log.info("Notificacion no encontrada para replay — id={} clientId={}", id, clientId);
                    return new NotificationNotFoundException(id);
                });

        if (!event.isFailed()) {
            log.warn("Replay rechazado — id={} status={} solo se puede reenviar si status=FAILED",
                    id, event.getStatus());
            throw new InvalidStatusForReplayException(id, event.getStatus());
        }

        eventPublisher.publishReplay(event);

        log.info("Replay publicado en Kafka — id={} clientId={} eventId={}",
                id, clientId, event.getEventId());
    }

    public static class NotificationNotFoundException extends RuntimeException {
        public NotificationNotFoundException(String id) {
            super("Notificacion no encontrada: " + id);
        }
    }

    public static class InvalidStatusForReplayException extends RuntimeException {
        public InvalidStatusForReplayException(String id, DeliveryStatus status) {
            super("No se puede reenviar la notificacion " + id + " con status " + status);
        }
    }
}
