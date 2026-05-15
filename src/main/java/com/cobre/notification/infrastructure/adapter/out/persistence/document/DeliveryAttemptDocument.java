package com.cobre.notification.infrastructure.adapter.out.persistence.document;

import com.cobre.notification.domain.model.DeliveryStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryAttemptDocument {

    private int attemptNumber;
    private String type;
    private int retryCount;
    private DeliveryStatus result;
    private int httpStatusCode;
    private String failureReason;
    private String webhookResponse;
    private Instant finishedAt;
}
