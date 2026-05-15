package com.cobre.notification.infrastructure.adapter.out.persistence.document;

import com.cobre.notification.domain.model.DeliveryStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "notification_events")
@CompoundIndex(name = "client_status_date_idx", def = "{'clientId': 1, 'createdAt': -1, 'status': 1}")
public class NotificationEventDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String eventId;

    private String clientId;
    private String eventType;
    private String content;
    private String deliveryDate;
    private DeliveryStatus status;
    private int retryCount;
    private String failureReason;
    private String webhookResponse;
    private boolean replay;
    private List<DeliveryAttemptDocument> attempts;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant deliveredAt;
}
