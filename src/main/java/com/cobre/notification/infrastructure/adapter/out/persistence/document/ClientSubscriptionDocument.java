package com.cobre.notification.infrastructure.adapter.out.persistence.document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.util.List;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "client_subscriptions")
public class ClientSubscriptionDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String clientId;

    private List<String> eventTypes;
}
