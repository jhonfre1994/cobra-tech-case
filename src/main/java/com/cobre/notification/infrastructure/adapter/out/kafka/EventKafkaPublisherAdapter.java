package com.cobre.notification.infrastructure.adapter.out.kafka;

import com.cobre.notification.domain.model.NotificationEvent;
import com.cobre.notification.domain.port.out.EventPublisherPort;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class EventKafkaPublisherAdapter implements EventPublisherPort {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${kafka.topics.platform-events}")
    private String platformEventsTopic;

    @Value("${kafka.topics.dlq}")
    private String dlqTopic;

    @Override
    public void publishToDlq(NotificationEvent event) {
        try {
            var content = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(dlqTopic, event.getClientId(), content);
            log.info("Evento publicado en DLQ — eventId={} clientId={} topic={}",
                    event.getEventId(), event.getClientId(), dlqTopic);
        } catch (JsonProcessingException e) {
            log.error("Error serializando evento para DLQ — eventId={}", event.getEventId(), e);
        }
    }

    @Override
    public void publishReplay(NotificationEvent event) {
        try {
            var replayEvent = event.toBuilder().replay(true).build();
            var content = objectMapper.writeValueAsString(replayEvent);
            kafkaTemplate.send(platformEventsTopic, event.getClientId(), content);
            log.info("Replay publicado en Kafka — eventId={} clientId={} topic={}",
                    event.getEventId(), event.getClientId(), platformEventsTopic);
        } catch (JsonProcessingException e) {
            log.error("Error serializando evento para replay — eventId={}", event.getEventId(), e);
        }
    }
}
