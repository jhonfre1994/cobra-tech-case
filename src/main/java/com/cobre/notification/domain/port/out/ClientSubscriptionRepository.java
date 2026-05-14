package com.cobre.notification.domain.port.out;

import com.cobre.notification.domain.model.ClientSubscription;

import java.util.Optional;

public interface ClientSubscriptionRepository {

    Optional<ClientSubscription> findByClientId(String clientId);

    boolean isSubscribed(String clientId, String eventType);
}
