package com.cobre.notification.domain.port.out;

import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.domain.model.NotificationEvent;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationEventRepository {

    NotificationEvent save(NotificationEvent event);

    Optional<NotificationEvent> findByEventId(String eventId);

    Optional<NotificationEvent> findByIdAndClientId(String id, String clientId);

    List<NotificationEvent> findByClientId(String clientId, DeliveryStatus status, Instant from, int page, int size);

    long countByClientId(String clientId, DeliveryStatus status, Instant from);
}
