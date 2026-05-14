package com.cobre.notification.infrastructure.adapter.out.persistence.repository;

import com.cobre.notification.infrastructure.adapter.out.persistence.document.ClientSubscriptionDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface ClientSubscriptionMongoRepository extends MongoRepository<ClientSubscriptionDocument, String> {

    Optional<ClientSubscriptionDocument> findByClientId(String clientId);
}
