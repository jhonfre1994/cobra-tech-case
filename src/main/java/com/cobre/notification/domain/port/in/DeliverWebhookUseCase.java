package com.cobre.notification.domain.port.in;

import com.cobre.notification.domain.model.NotificationEvent;

public interface DeliverWebhookUseCase {

    void deliver(NotificationEvent event);
}
