package com.cobre.notification.infrastructure.config;

import com.cobre.notification.infrastructure.adapter.out.persistence.document.ClientSubscriptionDocument;
import com.cobre.notification.infrastructure.adapter.out.persistence.document.NotificationEventDocument;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class MongoConfig {

    private final MongoTemplate mongoTemplate;

    @PostConstruct
    public void createIndexes() {
        createNotificationEventIndexes();
        createClientSubscriptionIndexes();
        log.info("Indices MongoDB creados correctamente");
    }

    private void createNotificationEventIndexes() {
        IndexOperations ops = mongoTemplate.indexOps(NotificationEventDocument.class);

        ops.ensureIndex(new Index()
                .on("eventId", Sort.Direction.ASC)
                .unique()
                .named("eventId_unique_idx"));

        ops.ensureIndex(new Index()
                .on("clientId", Sort.Direction.ASC)
                .on("createdAt", Sort.Direction.DESC)
                .on("status", Sort.Direction.ASC)
                .named("client_status_date_idx"));

        log.debug("Indices creados para notification_events");
    }

    private void createClientSubscriptionIndexes() {
        IndexOperations ops = mongoTemplate.indexOps(ClientSubscriptionDocument.class);

        ops.ensureIndex(new Index()
                .on("clientId", Sort.Direction.ASC)
                .unique()
                .named("clientId_unique_idx"));

        log.debug("Indices creados para client_subscriptions");
    }
}
