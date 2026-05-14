package com.cobre.notification.infrastructure.adapter.in.kafka;

import com.cobre.notification.domain.model.NotificationEvent;
import com.cobre.notification.domain.port.in.DeliverWebhookUseCase;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PlatformEventConsumer {

    private final DeliverWebhookUseCase deliverWebhookUseCase;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${kafka.topics.platform-events}",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consume(ConsumerRecord<String, String> record, Acknowledgment ack) {
        log.info("Evento recibido — topic={} partition={} offset={} key={}",
                record.topic(), record.partition(), record.offset(), record.key());

        try {
            var dto = objectMapper.readValue(record.value(), PlatformEventDto.class);

            if (dto.getEventId() == null || dto.getClientId() == null) {
                log.warn("Evento invalido — eventId o clientId nulo, descartando. payload={}",
                        record.value());
                ack.acknowledge();
                return;
            }

            log.info("Procesando evento — eventId={} clientId={} eventType={} isReplay={}",
                    dto.getEventId(), dto.getClientId(), dto.getEventType(), dto.isReplay());

            var event = NotificationEvent.builder()
                    .eventId(dto.getEventId())
                    .clientId(dto.getClientId())
                    .eventType(dto.getEventType())
                    .content(dto.getContent())
                    .deliveryDate(dto.getDeliveryDate())
                    .replay(dto.isReplay())
                    .build();

            deliverWebhookUseCase.deliver(event);

            ack.acknowledge();
            log.info("Evento procesado y offset confirmado — eventId={}", dto.getEventId());

        } catch (Exception e) {
            log.error("Error procesando evento — payload={} error={}",
                    record.value(), e.getMessage(), e);
            // No hacer ack — Kafka reintentará según la configuración del consumer
        }
    }
}
