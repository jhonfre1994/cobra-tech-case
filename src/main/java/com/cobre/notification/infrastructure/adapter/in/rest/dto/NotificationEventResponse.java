package com.cobre.notification.infrastructure.adapter.in.rest.dto;

import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.domain.model.NotificationEvent;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
public class NotificationEventResponse {

    private final String id;
    private final String eventId;
    private final String clientId;
    private final String eventType;
    private final String content;
    private final String deliveryDate;
    private final DeliveryStatus status;
    private final int retryCount;
    private final String failureReason;
    private final String webhookResponse;
    private final boolean replay;
    private final Instant createdAt;
    private final Instant updatedAt;
    private final Instant deliveredAt;

    public static NotificationEventResponse from(NotificationEvent event) {
        return NotificationEventResponse.builder()
                .id(event.getId())
                .eventId(event.getEventId())
                .clientId(event.getClientId())
                .eventType(event.getEventType())
                .content(event.getContent())
                .deliveryDate(event.getDeliveryDate())
                .status(event.getStatus())
                .retryCount(event.getRetryCount())
                .failureReason(event.getFailureReason())
                .webhookResponse(event.getWebhookResponse())
                .replay(event.isReplay())
                .createdAt(event.getCreatedAt())
                .updatedAt(event.getUpdatedAt())
                .deliveredAt(event.getDeliveredAt())
                .build();
    }
}
