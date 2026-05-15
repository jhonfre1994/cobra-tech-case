package com.cobre.notification.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.With;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Builder(toBuilder = true)
@With
public class NotificationEvent {

    private final String id;
    private final String eventId;
    private final String clientId;
    private final String eventType;
    private final String content;
    private final String deliveryDate;

    @Builder.Default
    private final DeliveryStatus status = DeliveryStatus.PENDING;

    @Builder.Default
    private final int retryCount = 0;

    private final String failureReason;
    private final String webhookResponse;

    @Builder.Default
    private final boolean replay = false;

    @Builder.Default
    private final List<DeliveryAttempt> attempts = new ArrayList<>();

    private final Instant createdAt;
    private final Instant updatedAt;
    private final Instant deliveredAt;

    public boolean isPending() {
        return DeliveryStatus.PENDING == this.status;
    }

    public boolean isFailed() {
        return DeliveryStatus.FAILED == this.status;
    }

    public boolean isDelivered() {
        return DeliveryStatus.DELIVERED == this.status;
    }

    public NotificationEvent markAsDelivered(int retryCount, int httpStatusCode, String webhookResponse) {
        var attempt = DeliveryAttempt.builder()
                .attemptNumber(attempts.size() + 1)
                .type(attempts.isEmpty() ? DeliveryAttempt.TYPE_ORIGINAL : DeliveryAttempt.TYPE_REPLAY)
                .retryCount(retryCount)
                .result(DeliveryStatus.DELIVERED)
                .httpStatusCode(httpStatusCode)
                .webhookResponse(webhookResponse)
                .finishedAt(Instant.now())
                .build();

        var updatedAttempts = new ArrayList<>(attempts);
        updatedAttempts.add(attempt);

        return this.withStatus(DeliveryStatus.DELIVERED)
                .withRetryCount(retryCount)
                .withWebhookResponse(webhookResponse)
                .withDeliveredAt(Instant.now())
                .withUpdatedAt(Instant.now())
                .withAttempts(updatedAttempts);
    }

    public NotificationEvent markAsFailed(int retryCount, int httpStatusCode, String reason, String webhookResponse) {
        var attempt = DeliveryAttempt.builder()
                .attemptNumber(attempts.size() + 1)
                .type(attempts.isEmpty() ? DeliveryAttempt.TYPE_ORIGINAL : DeliveryAttempt.TYPE_REPLAY)
                .retryCount(retryCount)
                .result(DeliveryStatus.FAILED)
                .httpStatusCode(httpStatusCode)
                .failureReason(reason)
                .webhookResponse(webhookResponse)
                .finishedAt(Instant.now())
                .build();

        var updatedAttempts = new ArrayList<>(attempts);
        updatedAttempts.add(attempt);

        return this.withStatus(DeliveryStatus.FAILED)
                .withRetryCount(retryCount)
                .withFailureReason(reason)
                .withWebhookResponse(webhookResponse)
                .withUpdatedAt(Instant.now())
                .withAttempts(updatedAttempts);
    }

    public NotificationEvent resetForReplay() {
        return this.withStatus(DeliveryStatus.PENDING)
                .withRetryCount(0)
                .withFailureReason(null)
                .withDeliveredAt(null)
                .withUpdatedAt(Instant.now());
    }
}
