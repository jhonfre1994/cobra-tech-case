package com.cobre.notification.domain.model;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

@Getter
@Builder
public class DeliveryAttempt {

    private final int attemptNumber;
    private final String type;
    private final int retryCount;
    private final DeliveryStatus result;
    private final int httpStatusCode;
    private final String failureReason;
    private final String webhookResponse;
    private final Instant finishedAt;

    public static final String TYPE_ORIGINAL = "ORIGINAL";
    public static final String TYPE_REPLAY   = "REPLAY";
}
