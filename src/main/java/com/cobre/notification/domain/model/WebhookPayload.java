package com.cobre.notification.domain.model;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
public class WebhookPayload {

    private final String notificationId;
    private final String eventId;
    private final String eventType;
    private final String clientId;
    private final String content;
    private final Instant timestamp;

    public static WebhookPayload from(NotificationEvent event) {
        return WebhookPayload.builder()
                .notificationId(event.getId())
                .eventId(event.getEventId())
                .eventType(event.getEventType())
                .clientId(event.getClientId())
                .content(event.getContent())
                .timestamp(Instant.now())
                .build();
    }
}
