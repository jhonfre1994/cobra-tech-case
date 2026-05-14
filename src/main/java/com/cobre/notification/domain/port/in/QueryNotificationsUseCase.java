package com.cobre.notification.domain.port.in;

import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.domain.model.NotificationEvent;

import java.time.Instant;
import java.util.List;

public interface QueryNotificationsUseCase {

    List<NotificationEvent> query(String clientId, DeliveryStatus status, Instant from, int page, int size);

    long count(String clientId, DeliveryStatus status, Instant from);
}
