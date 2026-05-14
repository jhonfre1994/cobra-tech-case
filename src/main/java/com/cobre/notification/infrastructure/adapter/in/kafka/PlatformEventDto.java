package com.cobre.notification.infrastructure.adapter.in.kafka;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class PlatformEventDto {

    // Campos del evento original de la plataforma (snake_case del JSON)
    @JsonProperty("event_id")
    @JsonAlias("eventId")
    private String eventId;

    @JsonProperty("event_type")
    @JsonAlias("eventType")
    private String eventType;

    @JsonProperty("client_id")
    @JsonAlias("clientId")
    private String clientId;

    @JsonProperty("content")
    private String content;

    @JsonProperty("delivery_date")
    @JsonAlias("deliveryDate")
    private String deliveryDate;

    @JsonProperty("replay")
    private boolean replay;
}
