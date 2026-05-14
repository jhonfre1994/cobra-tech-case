package com.cobre.notification.domain.port.in;

import com.cobre.notification.domain.model.NotificationEvent;

import java.util.Optional;

public interface GetNotificationUseCase {

    Optional<NotificationEvent> getByIdAndClientId(String id, String clientId);
}
