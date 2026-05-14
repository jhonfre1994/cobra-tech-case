package com.cobre.notification.infrastructure.adapter.out.persistence.adapter;

import com.cobre.notification.domain.model.ClientSubscription;
import com.cobre.notification.domain.port.out.ClientSubscriptionRepository;
import com.cobre.notification.infrastructure.adapter.out.persistence.repository.ClientSubscriptionMongoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class ClientSubscriptionRepositoryAdapter implements ClientSubscriptionRepository {

    private final ClientSubscriptionMongoRepository mongoRepository;

    @Override
    public Optional<ClientSubscription> findByClientId(String clientId) {
        return mongoRepository.findByClientId(clientId).map(doc ->
                ClientSubscription.builder()
                        .clientId(doc.getClientId())
                        .eventTypes(doc.getEventTypes())
                        .build()
        );
    }

    @Override
    public boolean isSubscribed(String clientId, String eventType) {
        return mongoRepository.findByClientId(clientId)
                .map(doc -> doc.getEventTypes() != null && doc.getEventTypes().contains(eventType))
                .orElse(false);
    }
}
