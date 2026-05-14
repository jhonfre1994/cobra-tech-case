# Tareas de implementación — Notification Service

---

## Fase 1 — Dominio compartido

- [x] **1.1** Crear enum `DeliveryStatus` → `PENDING`, `DELIVERED`, `FAILED`
- [x] **1.2** Crear entidad de dominio `NotificationEvent`
- [x] **1.3** Crear entidad de dominio `ClientSubscription`

---

## Fase 2 — Puertos compartidos

- [x] **2.1** Crear puerto de salida `NotificationEventRepository` (interface)
- [x] **2.2** Crear puerto de salida `ClientSubscriptionRepository` (interface)

---

## ═══════════════════════════════════════
## NOTIFICATION DELIVERY WORKER
## ═══════════════════════════════════════

### Fase 3 — Puertos del Delivery Worker

- [x] **3.1** Crear puerto de entrada `DeliverWebhookUseCase` (interface)
- [x] **3.2** Crear puerto de salida `WebhookClientPort` (interface)
- [x] **3.3** Crear puerto de salida `ClientValidationPort` (interface)
- [x] **3.4** Crear puerto de salida `EventPublisherPort` (interface)

### Fase 4 — Caso de uso del Delivery Worker

- [x] **4.1** Implementar `DeliverWebhookUseCaseImpl`
  - Idempotency check por `event_id` en MongoDB
  - Si `status=PENDING` → servicio se cayó, retomar entrega
  - Validar cliente activo vía `ClientValidationPort`
  - Validar suscripción vía `ClientSubscriptionRepository`
  - INSERT `notification_event` con `status=PENDING`
  - Llamar al webhook vía `WebhookClientPort`
  - 2xx → `markAsDelivered()`
  - 4xx → `markAsFailed()` + publicar en DLQ
  - 5xx/timeout → retry con exponential backoff + jitter → si se agotan → `markAsFailed()` + DLQ
  - Si `isReplay=true` → `resetForReplay()` antes de entregar
  - **Logs:** inicio, validaciones, resultado, reintentos, DLQ
  - **Métricas:** `notifications.delivered.total`, `notifications.failed.total`, `webhook.response.latency`, `notifications.dlq.total`, `notifications.retry.count`

### Fase 5 — Adaptadores de salida del Delivery Worker

- [x] **5.1** Crear `NotificationEventDocument` (documento MongoDB)
- [x] **5.2** Crear `NotificationEventMongoRepository` (extends MongoRepository)
- [x] **5.3** Crear `NotificationEventRepositoryAdapter` (implementa `NotificationEventRepository`)
- [x] **5.4** Crear `ClientSubscriptionDocument` (documento MongoDB)
- [x] **5.5** Crear `ClientSubscriptionMongoRepository` (extends MongoRepository)
- [x] **5.6** Crear `ClientSubscriptionRepositoryAdapter` (implementa `ClientSubscriptionRepository`)
- [x] **5.7** Crear `WebhookHttpClientAdapter` (WebClient + Resilience4j retry)
- [x] **5.8** Crear `ClientValidationSdkAdapter` (mock — retorna `true` para todos los clientes)
- [x] **5.9** Crear `EventKafkaPublisherAdapter` (KafkaTemplate → DLQ y replay)

### Fase 6 — Adaptador de entrada del Delivery Worker

- [x] **6.1** Crear `PlatformEventConsumer` (@KafkaListener en `platform.events`)
  - Deserializar evento
  - Detectar flag `isReplay`
  - Llamar a `DeliverWebhookUseCase`
  - **Logs:** evento consumido, client_id, event_type, isReplay

---

## ═══════════════════════════════════════
## NOTIFICATION SELF-SERVICE API
## ═══════════════════════════════════════

### Fase 7 — Puertos de la Self-Service API

- [x] **7.1** Crear puerto de entrada `QueryNotificationsUseCase` (interface)
- [x] **7.2** Crear puerto de entrada `GetNotificationUseCase` (interface)
- [x] **7.3** Crear puerto de entrada `ReplayNotificationUseCase` (interface)

### Fase 8 — Casos de uso de la Self-Service API

- [x] **8.1** Implementar `QueryNotificationsUseCaseImpl`
  - Buscar notificaciones por `client_id` con filtros opcionales (`status`, `from`)
  - Retornar resultado paginado
  - **Logs:** filtros aplicados, total de resultados

- [x] **8.2** Implementar `GetNotificationUseCaseImpl`
  - Buscar por `id` Y `client_id` — protección BOLA
  - Retornar 404 si no existe o no pertenece al cliente
  - **Logs:** found / not found

- [x] **8.3** Implementar `ReplayNotificationUseCaseImpl`
  - Buscar notificación por `id` Y `client_id`
  - Validar que `status=FAILED`
  - Publicar en Kafka `platform.events` con `isReplay=true` via `EventPublisherPort`
  - Retornar 202 Accepted
  - **Logs:** replay solicitado, evento publicado
  - **Métricas:** `notifications.replay.total`

### Fase 9 — Adaptador de entrada de la Self-Service API

- [x] **9.1** Crear `NotificationEventController` (REST endpoints)
  - `GET /notification_events?status=&from=&page=&size=`
  - `GET /notification_events/{id}`
  - `POST /notification_events/{id}/replay`

- [x] **9.2** Crear DTOs de respuesta
  - `NotificationEventResponse`
  - `PageResponse<T>`

---

## ═══════════════════════════════════════
## CONFIGURACIÓN E INFRAESTRUCTURA
## ═══════════════════════════════════════

### Fase 10 — Configuración

- [x] **10.1** Crear `KafkaConfig` (KafkaTemplate, ConsumerFactory, topics)
- [x] **10.2** Crear `MongoConfig` (índices: `event_id` unique, `client_id + created_at + status`)
- [x] **10.3** Crear `WebClientConfig` (WebClient bean con timeout)
- [ ] **10.4** Crear `Resilience4jConfig` (retry con exponential backoff + jitter)
- [x] **10.5** ~~MetricsConfig~~ — no requerido, Spring Boot auto-configura MeterRegistry

### Fase 11 — DataLoader

- [x] **11.1** Crear `NotificationEventDataLoader` (ApplicationRunner)
  - Leer `notification_events.json`
  - Mapear al modelo de dominio
  - Persistir en MongoDB solo si la colección está vacía

### Fase 12 — Tests

- [ ] **12.1** Tests unitarios `DeliverWebhookUseCaseImpl` (mock de puertos)
- [ ] **12.2** Tests unitarios `QueryNotificationsUseCaseImpl`
- [ ] **12.3** Tests unitarios `ReplayNotificationUseCaseImpl`
- [ ] **12.4** Tests de integración REST controller (MockMvc)
- [ ] **12.5** Test de integración MongoDB (Testcontainers)
- [ ] **12.6** Test del Kafka consumer (EmbeddedKafka)

---

## Notas

- `WEBHOOK_URL` se configura como variable de entorno el día de la presentación
- `ClientValidationSdkAdapter` es un mock que retorna `true` para todos los clientes
- La autenticación y seguridad se documenta como mitigación OWASP pero no se implementa en el código
