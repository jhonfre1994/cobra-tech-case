# Diagramas C4 — Sistema de Notificaciones Cobre

---

## Nivel 1 — Context

```plantuml
@startuml C4_Context
!include https://raw.githubusercontent.com/plantuml-stdlib/C4-PlantUML/master/C4_Context.puml

LAYOUT_WITH_LEGEND()

title Diagrama de Contexto — Sistema de Notificaciones Cobre

Person(client, "Cliente", "Consulta sus notificaciones\nvía API de autoservicio\ny solicita reenvíos")

Person(monitoring, "Equipo de Monitoreo", "Monitorea el comportamiento\ndel sistema en tiempo real\ne identifica desviaciones")

System(deliveryWorker, "Notification Delivery Worker", "Consume eventos de la plataforma,\nvalida clientes y suscripciones,\ny entrega notificaciones al webhook.\nServicio interno — no expuesto a internet")

System(selfServiceApi, "Notification Self-Service API", "Expone endpoints REST públicos\npara que los clientes consulten\nsus notificaciones y soliciten reenvíos")

System_Ext(platformServices, "Platform Services", "Servicios internos de Cobre\n(cuentas, pagos, transacciones)\nque generan los eventos")

System_Ext(webhookEndpoint, "Webhook Endpoint", "URL única configurada\ndonde se entregan todas\nlas notificaciones vía HTTPS")

System_Ext(clientSdk, "Client SDK", "Valida si el cliente existe\ny está activo en la plataforma\nde Cobre")

Rel(platformServices, deliveryWorker, "Publica eventos", "Kafka")
Rel(deliveryWorker, webhookEndpoint, "Entrega notificaciones", "HTTPS POST")
Rel(deliveryWorker, clientSdk, "Valida cliente activo", "SDK interno")
Rel(client, selfServiceApi, "Consulta notificaciones\ny solicita reenvíos", "REST API / HTTPS")
Rel(selfServiceApi, deliveryWorker, "Solicita reenvío", "Kafka")
Rel(monitoring, deliveryWorker, "Monitorea métricas", "Prometheus / Grafana")
Rel(monitoring, selfServiceApi, "Monitorea métricas", "Prometheus / Grafana")

@enduml
```

---

## Nivel 2 — Container

```plantuml
@startuml C4_Container
!include https://raw.githubusercontent.com/plantuml-stdlib/C4-PlantUML/master/C4_Container.puml

LAYOUT_WITH_LEGEND()

title Diagrama de Contenedores - Sistema de Notificaciones Cobre

Person_Ext(client, "Cliente", "Consulta notificaciones")
Person(monitoring, "Equipo de Monitoreo", "Monitorea metricas")

System_Ext(platformServices, "Platform Services", "Genera eventos")
System_Ext(webhookEndpoint, "Webhook Endpoint", "Recibe notificaciones")
System_Ext(clientSdk, "Client SDK", "Valida cliente activo")

System_Boundary(notificationSystem, "Notification Service") {

    Container(deliveryWorker, "Delivery Worker", "Spring Boot 3", "Entrega notificaciones al webhook")

    Container(selfServiceApi, "Self-Service API", "Spring Boot 3", "API REST para clientes")

    ContainerDb(mongo, "MongoDB", "Base de datos", "notification_events / client_subscriptions")

    Container(kafka, "Kafka", "platform.events", "Eventos de plataforma y replays")

    Container(kafkaDlq, "Kafka DLQ", "platform.events.dlq", "Eventos fallidos")

}

Rel(platformServices, kafka, "Publica eventos", "Kafka Producer")
Rel(selfServiceApi, kafka, "Publica replay", "Kafka Producer")
Rel(kafka, deliveryWorker, "Consume eventos y replays", "Kafka Consumer")
Rel(deliveryWorker, clientSdk, "Valida cliente activo", "SDK interno")
Rel(deliveryWorker, mongo, "Valida suscripcion y persiste estado", "Spring Data MongoDB")
Rel(deliveryWorker, webhookEndpoint, "Entrega notificacion", "HTTPS POST")
Rel(deliveryWorker, kafkaDlq, "Publica evento fallido", "Kafka Producer")
Rel(client, selfServiceApi, "Consulta y replay", "REST API / HTTPS")
Rel(selfServiceApi, mongo, "Consulta notification_events", "Spring Data MongoDB")
Rel(monitoring, deliveryWorker, "Monitorea metricas", "Prometheus / Grafana")
Rel(monitoring, selfServiceApi, "Monitorea metricas", "Prometheus / Grafana")

@enduml
```

---

## Nivel 3a — Component: Notification Delivery Worker

```plantuml
@startuml C4_Component_Delivery
!include https://raw.githubusercontent.com/plantuml-stdlib/C4-PlantUML/master/C4_Component.puml

LAYOUT_WITH_LEGEND()

title Notification Delivery Worker — Componentes (Arquitectura Hexagonal)

Container_Ext(kafka, "Kafka", "Message Broker", "topic: platform.events")
Container_Ext(kafkaDlq, "Kafka DLQ", "Message Broker", "topic: platform.events.dlq")
ContainerDb_Ext(mongo, "MongoDB", "Base de datos documental", "notification_events\nclient_subscriptions")
Container_Ext(clientSdk, "Client SDK", "SDK interno", "Valida si el cliente existe y esta activo")
Container_Ext(webhookEndpoint, "Webhook Endpoint", "HTTPS", "URL unica configurada")

Container_Boundary(deliveryWorker, "Notification Delivery Worker") {

    ' Inbound Adapter
    Component(kafkaConsumer, "Kafka Consumer", "Spring Kafka", "Consume eventos y replays\ndel topic platform.events")

    ' Use Case
    Component(deliverUC, "Deliver Webhook\nUse Case", "Spring Service", "Valida cliente via SDK,\nvalida suscripcion en MongoDB,\ngestiona idempotencia\ny entrega al webhook")

    ' Outbound Adapters
    Component(notificationRepo, "Notification\nRepository", "Spring Data MongoDB", "Persiste y consulta\nnotification_events")
    Component(subscriptionRepo, "Subscription\nRepository", "Spring Data MongoDB", "Consulta client_subscriptions\npara validar eventType")
    Component(clientAdapter, "Client SDK\nAdapter", "SDK Client", "Valida que el cliente\nexiste y esta activo")
    Component(webhookClient, "Webhook\nHTTP Client", "WebClient + Resilience4j", "Entrega notificaciones\nvia HTTPS con retry")
    Component(dlqProducer, "DLQ Producer\nAdapter", "Spring Kafka", "Publica eventos fallidos\nen el topic DLQ")

}

Rel(kafka, kafkaConsumer, "Consume eventos y replays", "Kafka")
Rel(kafkaConsumer, deliverUC, "deliver(event)")
Rel(deliverUC, clientAdapter, "isActiveClient(clientId)")
Rel(deliverUC, subscriptionRepo, "findSubscription(clientId, eventType)")
Rel(deliverUC, notificationRepo, "save / updateStatus")
Rel(deliverUC, webhookClient, "send(payload)")
Rel(deliverUC, dlqProducer, "publish(failedEvent)")
Rel(clientAdapter, clientSdk, "SDK interno")
Rel(subscriptionRepo, mongo, "Spring Data MongoDB")
Rel(notificationRepo, mongo, "Spring Data MongoDB")
Rel(webhookClient, webhookEndpoint, "HTTPS POST")
Rel(dlqProducer, kafkaDlq, "Kafka Producer")

@enduml
```

---

## Nivel 3b — Component: Notification Self-Service API

```plantuml
@startuml C4_Component_API
!include https://raw.githubusercontent.com/plantuml-stdlib/C4-PlantUML/master/C4_Component.puml

LAYOUT_WITH_LEGEND()

title Notification Self-Service API — Componentes (Arquitectura Hexagonal)

Person_Ext(client, "Cliente", "Consulta notificaciones\ny solicita reenvíos")
ContainerDb_Ext(mongo, "MongoDB", "Base de datos documental", "notification_events")
Container_Ext(kafka, "Kafka", "Message Broker", "topic: platform.events")

Container_Boundary(selfServiceApi, "Notification Self-Service API") {

    ' Inbound Adapter
    Component(restController, "REST Controller", "Spring MVC", "Expone los endpoints\nde la API de autoservicio")

    ' Use Cases
    Component(queryUC, "Query Notifications\nUse Case", "Spring Service", "Lista notificaciones\ncon filtros y paginación")
    Component(getUC, "Get Notification\nUse Case", "Spring Service", "Obtiene el detalle\nde una notificación")
    Component(replayUC, "Replay Notification\nUse Case", "Spring Service", "Valida status=FAILED y publica\nsolicitud de reenvío en Kafka")

    ' Outbound Adapters
    Component(notificationRepo, "Notification\nRepository", "Spring Data MongoDB\n[READ ONLY]", "Solo consulta notification_events\nLas escrituras las realiza\nel Delivery Worker")
    Component(replayProducer, "Replay Producer\nAdapter", "Spring Kafka", "Publica replay en topic\nplatform.events con flag isReplay=true")

}

Rel(client, restController, "GET /notification_events\nGET /notification_events/{id}\nPOST /replay", "HTTPS")
Rel(restController, queryUC, "query(clientId, filters)")
Rel(restController, getUC, "getById(id, clientId)")
Rel(restController, replayUC, "replay(id, clientId)")
Rel(replayUC, notificationRepo, "findByIdAndClientId()\nvalida status=FAILED")
Rel(replayUC, replayProducer, "publish(event, isReplay=true)")
Rel(queryUC, notificationRepo, "findAll(clientId, filters)")
Rel(getUC, notificationRepo, "findByIdAndClientId()")
Rel(notificationRepo, mongo, "Spring Data MongoDB - solo SELECT")
Rel(replayProducer, kafka, "Kafka Producer")

@enduml
```
