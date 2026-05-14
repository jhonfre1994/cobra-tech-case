package com.cobre.notification.infrastructure.adapter.out.persistence.repository;

import com.cobre.notification.domain.model.DeliveryStatus;
import com.cobre.notification.infrastructure.adapter.out.persistence.document.NotificationEventDocument;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationEventMongoRepository extends MongoRepository<NotificationEventDocument, String> {

    Optional<NotificationEventDocument> findByEventId(String eventId);

    Optional<NotificationEventDocument> findByIdAndClientId(String id, String clientId);

    List<NotificationEventDocument> findByClientIdAndStatusAndCreatedAtGreaterThanEqual(
            String clientId, DeliveryStatus status, Instant from, Pageable pageable);

    List<NotificationEventDocument> findByClientIdAndCreatedAtGreaterThanEqual(
            String clientId, Instant from, Pageable pageable);

    List<NotificationEventDocument> findByClientId(String clientId, Pageable pageable);

    long countByClientIdAndStatusAndCreatedAtGreaterThanEqual(String clientId, DeliveryStatus status, Instant from);

    long countByClientIdAndCreatedAtGreaterThanEqual(String clientId, Instant from);

    long countByClientId(String clientId);
}
