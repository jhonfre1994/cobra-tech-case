package com.cobre.notification.domain.model;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class ClientSubscription {

    private final String clientId;
    private final List<String> eventTypes;

    public boolean isSubscribedTo(String eventType) {
        return eventTypes != null && eventTypes.contains(eventType);
    }
}
