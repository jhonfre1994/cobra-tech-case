package com.cobre.notification.infrastructure.adapter.out.persistence.adapter;

import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.domain.model.NotificationEvent;
import com.cobre.notification.domain.port.out.NotificationEventRepository;
import com.cobre.notification.domain.model.DeliveryAttempt;
import com.cobre.notification.infrastructure.adapter.out.persistence.document.DeliveryAttemptDocument;
import com.cobre.notification.infrastructure.adapter.out.persistence.document.NotificationEventDocument;
import com.cobre.notification.infrastructure.adapter.out.persistence.repository.NotificationEventMongoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class NotificationEventRepositoryAdapter implements NotificationEventRepository {

    private final NotificationEventMongoRepository mongoRepository;

    @Override
    public NotificationEvent save(NotificationEvent event) {
        var doc = toDocument(event);
        var saved = mongoRepository.save(doc);
        return toDomain(saved);
    }

    @Override
    public Optional<NotificationEvent> findByEventId(String eventId) {
        return mongoRepository.findByEventId(eventId).map(this::toDomain);
    }

    @Override
    public Optional<NotificationEvent> findByIdAndClientId(String id, String clientId) {
        return mongoRepository.findByIdAndClientId(id, clientId).map(this::toDomain);
    }

    @Override
    public List<NotificationEvent> findByClientId(String clientId, DeliveryStatus status, Instant from, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        List<NotificationEventDocument> docs;

        if (status != null && from != null) {
            docs = mongoRepository.findByClientIdAndStatusAndCreatedAtGreaterThanEqual(clientId, status, from, pageable);
        } else if (from != null) {
            docs = mongoRepository.findByClientIdAndCreatedAtGreaterThanEqual(clientId, from, pageable);
        } else if (status != null) {
            docs = mongoRepository.findByClientIdAndStatusAndCreatedAtGreaterThanEqual(clientId, status, Instant.EPOCH, pageable);
        } else {
            docs = mongoRepository.findByClientId(clientId, pageable);
        }

        return docs.stream().map(this::toDomain).toList();
    }

    @Override
    public long countByClientId(String clientId, DeliveryStatus status, Instant from) {
        if (status != null && from != null) {
            return mongoRepository.countByClientIdAndStatusAndCreatedAtGreaterThanEqual(clientId, status, from);
        } else if (from != null) {
            return mongoRepository.countByClientIdAndCreatedAtGreaterThanEqual(clientId, from);
        }
        return mongoRepository.countByClientId(clientId);
    }

    private NotificationEventDocument toDocument(NotificationEvent event) {
        return NotificationEventDocument.builder()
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
                .attempts(event.getAttempts().stream().map(this::toAttemptDocument).toList())
                .createdAt(event.getCreatedAt())
                .updatedAt(event.getUpdatedAt())
                .deliveredAt(event.getDeliveredAt())
                .build();
    }

    private NotificationEvent toDomain(NotificationEventDocument doc) {
        return NotificationEvent.builder()
                .id(doc.getId())
                .eventId(doc.getEventId())
                .clientId(doc.getClientId())
                .eventType(doc.getEventType())
                .content(doc.getContent())
                .deliveryDate(doc.getDeliveryDate())
                .status(doc.getStatus())
                .retryCount(doc.getRetryCount())
                .failureReason(doc.getFailureReason())
                .webhookResponse(doc.getWebhookResponse())
                .replay(doc.isReplay())
                .attempts(doc.getAttempts() == null ? new java.util.ArrayList<>() :
                        doc.getAttempts().stream().map(this::toAttemptDomain).toList())
                .createdAt(doc.getCreatedAt())
                .updatedAt(doc.getUpdatedAt())
                .deliveredAt(doc.getDeliveredAt())
                .build();
    }

    private DeliveryAttemptDocument toAttemptDocument(DeliveryAttempt attempt) {
        return DeliveryAttemptDocument.builder()
                .attemptNumber(attempt.getAttemptNumber())
                .type(attempt.getType())
                .retryCount(attempt.getRetryCount())
                .result(attempt.getResult())
                .httpStatusCode(attempt.getHttpStatusCode())
                .failureReason(attempt.getFailureReason())
                .webhookResponse(attempt.getWebhookResponse())
                .finishedAt(attempt.getFinishedAt())
                .build();
    }

    private DeliveryAttempt toAttemptDomain(DeliveryAttemptDocument doc) {
        return DeliveryAttempt.builder()
                .attemptNumber(doc.getAttemptNumber())
                .type(doc.getType())
                .retryCount(doc.getRetryCount())
                .result(doc.getResult())
                .httpStatusCode(doc.getHttpStatusCode())
                .failureReason(doc.getFailureReason())
                .webhookResponse(doc.getWebhookResponse())
                .finishedAt(doc.getFinishedAt())
                .build();
    }
}
