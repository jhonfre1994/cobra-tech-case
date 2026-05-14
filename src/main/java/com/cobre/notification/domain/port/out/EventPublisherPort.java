package com.cobre.notification.domain.port.out;

import com.cobre.notification.domain.model.NotificationEvent;

public interface EventPublisherPort {

    void publishToDlq(NotificationEvent event);

    void publishReplay(NotificationEvent event);
}
