# Diagramas de Secuencia — Sistema de Notificaciones Cobre

---

## Diagrama 1 — POST /notification_events/{id}/replay

```
title POST /notification_events/{id}/replay

Cliente->Self-Service API: POST /notification_events/{id}/replay

Self-Service API->MongoDB: findByIdAndClientId(id, clientId)
note right of MongoDB: solo lectura

alt evento no encontrado
    MongoDB-->Self-Service API: null
    Self-Service API-->Cliente: 404 Not Found
else status != FAILED
    MongoDB-->Self-Service API: status != FAILED
    Self-Service API-->Cliente: 409 Conflict
else status = FAILED
    MongoDB-->Self-Service API: NotificationEvent (FAILED)
    Self-Service API->Kafka: publish(event, isReplay=true)
    note right of Kafka: topic: platform.events\nmismo topic que Platform Services
    Self-Service API-->Cliente: 202 Accepted

    note over Kafka: procesamiento asincrono

    Kafka->Delivery Worker: consume(event)
    Delivery Worker->MongoDB: UPDATE status=PENDING, retry_count=0
    Delivery Worker->Subscription SDK: isSubscribed(clientId, eventType)
    Subscription SDK-->Delivery Worker: true
    Delivery Worker->Webhook URL: POST (HTTPS)

    alt 2xx
        Webhook URL-->Delivery Worker: 200 OK
        Delivery Worker->MongoDB: UPDATE status=DELIVERED
    else error recuperable
        note over Delivery Worker: exponential backoff + jitter\nhasta 5 reintentos
        Delivery Worker->MongoDB: UPDATE status=FAILED
        Delivery Worker->Kafka DLQ: publish(failedEvent)
    end
end
```

---

## Diagrama 2 — Entrega de notificación al webhook (Delivery Worker)

```
title Entrega de notificación al webhook

Platform Service->Kafka: publish(event)
note right of Kafka: topic: platform.events

Kafka->Notification Service: consume(event)

Notification Service->MongoDB: findByEventId(event.id)
note right of MongoDB: idempotency check\n(unique index en event_id)

alt status=DELIVERED o FAILED
    MongoDB-->Notification Service: DELIVERED / FAILED
    note over Notification Service: evento ya procesado - descartado
else status=PENDING
    MongoDB-->Notification Service: PENDING
    note over Notification Service: servicio se cayó - retomar entrega
    Notification Service->Client SDK: isActiveClient(clientId)
    Client SDK-->Notification Service: true
    Notification Service->MongoDB: findSubscription(clientId, eventType)
    note right of MongoDB: colección: client_subscriptions
    MongoDB-->Notification Service: suscripción activa
    Notification Service->Webhook URL: POST (HTTPS)
else evento nuevo
    MongoDB-->Notification Service: null

    Notification Service->Client SDK: isActiveClient(clientId)
    note right of Client SDK: valida que el cliente\nexiste y está activo

    alt cliente no existe o inactivo
        Client SDK-->Notification Service: false
        note over Notification Service: evento descartado
    else cliente activo
        Client SDK-->Notification Service: true
        Notification Service->MongoDB: findSubscription(clientId, eventType)
        note right of MongoDB: colección: client_subscriptions

        alt sin suscripción para este eventType
            MongoDB-->Notification Service: null
            note over Notification Service: evento descartado
        else suscripción activa
            MongoDB-->Notification Service: subscription
        note over Notification Service: webhookUrl viene de configuración\n(application.yml / env var)
        Notification Service->MongoDB: INSERT notification_event (status=PENDING)
        note right of MongoDB: único write inicial

        Notification Service->Webhook URL: POST (HTTPS)

        alt 2xx
            Webhook URL-->Notification Service: 200 OK
            Notification Service->MongoDB: UPDATE status=DELIVERED, retry_count
        else 4xx - error no recuperable
            Webhook URL-->Notification Service: 4xx
            Notification Service->MongoDB: UPDATE status=FAILED, retry_count
            Notification Service->Kafka DLQ: publish(failedEvent)
            note right of Kafka DLQ: topic: platform.events.dlq
        else 5xx / timeout / 429 - error recuperable
            loop hasta 5 reintentos en memoria - exponential backoff + jitter
                Webhook URL-->Notification Service: error
                note over Notification Service: retry_count++ en memoria\nsin escribir en DB
                Notification Service->Webhook URL: POST (HTTPS)
                alt 2xx en reintento
                    Webhook URL-->Notification Service: 200 OK
                    Notification Service->MongoDB: UPDATE status=DELIVERED, retry_count
                end
            end
            note over Notification Service: reintentos agotados
            Notification Service->MongoDB: UPDATE status=FAILED, retry_count
            Notification Service->Kafka DLQ: publish(failedEvent)
            note right of Kafka DLQ: topic: platform.events.dlq
        end
        end
    end
end
```

---

## Diagrama 3 — GET /notification_events

```
title GET /notification_events

Cliente->Self-Service API: GET /notification_events?status=FAILED&from=2024-01-01&page=0&size=20
note right of Cliente: Header: X-Client-Id: CLIENT001

Self-Service API->Self-Service API: extraer clientId del header X-Client-Id

alt clientId ausente o invalido
    Self-Service API-->Cliente: 400 Bad Request
else clientId valido
    Self-Service API->MongoDB: findByClientId(clientId, status, from, page, size)
    note right of MongoDB: { client_id: clientId,\nstatus: status,\ncreated_at: { $gte: from } }\n.sort({ created_at: -1 })\n.skip(page*size).limit(size)

    MongoDB-->Self-Service API: List<NotificationEvent>

    Self-Service API->MongoDB: countByClientId(clientId, status, from)
    MongoDB-->Self-Service API: totalElements

    Self-Service API-->Cliente: 200 OK
    note right of Cliente: {\n  data: [ lista de notificaciones ],\n  page: 0,\n  size: 20,\n  totalElements: 5,\n  totalPages: 1\n}
end
```

---

## Diagrama 4 — GET /notification_events/{id}

```
title GET /notification_events/{id}

Cliente->Self-Service API: GET /notification_events/abc-123
note right of Cliente: Header: X-Client-Id: CLIENT001

Self-Service API->Self-Service API: extraer clientId del header X-Client-Id

Self-Service API->MongoDB: findByIdAndClientId(id, clientId)
note right of MongoDB: { _id: id,\nclient_id: clientId }

alt no encontrado o no pertenece al cliente
    MongoDB-->Self-Service API: null
    Self-Service API-->Cliente: 404 Not Found
    note right of Cliente: {\n  status: 404,\n  error: "Not Found",\n  message: "Notificacion no encontrada: abc-123"\n}
else encontrado
    MongoDB-->Self-Service API: NotificationEvent
    Self-Service API-->Cliente: 200 OK
    note right of Cliente: {\n  id, eventId, eventType,\n  clientId, content,\n  status, retryCount,\n  failureReason, webhookResponse,\n  createdAt, deliveredAt\n}
end
```
