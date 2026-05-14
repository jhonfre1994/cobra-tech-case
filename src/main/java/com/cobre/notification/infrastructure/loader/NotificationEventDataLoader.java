package com.cobre.notification.infrastructure.loader;

import com.cobre.notification.infrastructure.adapter.out.persistence.document.ClientSubscriptionDocument;
import com.cobre.notification.infrastructure.adapter.out.persistence.repository.ClientSubscriptionMongoRepository;
import com.cobre.notification.infrastructure.adapter.out.persistence.repository.NotificationEventMongoRepository;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationEventDataLoader implements ApplicationRunner {

    private final NotificationEventMongoRepository notificationRepo;
    private final ClientSubscriptionMongoRepository subscriptionRepo;
    private final ObjectMapper objectMapper;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        log.info("DataLoader — iniciando carga de client_subscriptions");
        loadClientSubscriptions();
        log.info("DataLoader — carga completada");
    }

    private void loadClientSubscriptions() throws Exception {
        if (subscriptionRepo.count() > 0) {
            log.info("DataLoader — client_subscriptions ya tiene datos, saltando carga");
            return;
        }

        var resource = new ClassPathResource("notification_events.json");
        var wrapper = objectMapper.readValue(resource.getInputStream(), EventWrapper.class);

        // Agrupa los event_types por client_id para construir las suscripciones
        Map<String, List<String>> subscriptionsByClient = wrapper.getEvents().stream()
                .collect(Collectors.groupingBy(
                        EventDto::getClientId,
                        Collectors.mapping(EventDto::getEventType, Collectors.toList())
                ));

        var subscriptions = subscriptionsByClient.entrySet().stream()
                .map(entry -> ClientSubscriptionDocument.builder()
                        .clientId(entry.getKey())
                        .eventTypes(entry.getValue().stream().distinct().toList())
                        .build())
                .toList();

        subscriptionRepo.saveAll(subscriptions);
        log.info("DataLoader — {} client_subscriptions cargadas: {}",
                subscriptions.size(),
                subscriptions.stream().map(ClientSubscriptionDocument::getClientId).toList());
    }

    // ── DTOs internos — mapean el formato externo del JSON ──

    @Getter
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    static class EventWrapper {
        private List<EventDto> events;
    }

    @Getter
    @NoArgsConstructor
    @JsonIgnoreProperties(ignoreUnknown = true)
    static class EventDto {

        @JsonProperty("event_id")
        private String eventId;

        @JsonProperty("event_type")
        private String eventType;

        @JsonProperty("client_id")
        private String clientId;
    }
}
