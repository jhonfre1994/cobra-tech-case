# Notification Service — Cobre Platform

Sistema de notificaciones event-driven para la plataforma Cobre. Consume eventos generados por los servicios de la plataforma (pagos, cuentas, transacciones) y los entrega vía webhook, además de exponer una API REST de autoservicio para que los clientes consulten y gestionen sus notificaciones.

---

## Alcance

| Componente | Descripción |
|---|---|
| **Notification Delivery Worker** | Consume eventos de Kafka, valida suscripciones y entrega notificaciones al webhook configurado con estrategia de reintentos |
| **Notification Self-Service API** | API REST que permite a los clientes consultar sus notificaciones y solicitar reenvíos |

---

## Stack tecnológico

- **Java 21** + **Spring Boot 3.2**
- **MongoDB** — persistencia de eventos y suscripciones
- **Apache Kafka** — mensajería event-driven
- **WebClient** — cliente HTTP no-bloqueante para entrega al webhook
- **Resilience4j** — reintentos con exponential backoff + jitter
- **Micrometer + Prometheus** — métricas y observabilidad
- **Arquitectura Hexagonal** — separación de dominio, puertos y adaptadores

---

## Requisitos

- Java 21+
- Docker + Docker Compose
- Maven 3.8+

---

## Levantar la infraestructura

```bash
docker-compose up -d
```

Levanta:

| Servicio | URL |
|---|---|
| MongoDB | `localhost:27017` |
| Mongo Express (UI) | `http://localhost:8081` |
| Kafka | `localhost:9092` |
| Kafka UI | `http://localhost:8082` |

---

## Ejecutar la aplicación

```bash
export JAVA_HOME=/path/to/java21
mvn spring-boot:run
```

Al arrancar, el `DataLoader` carga automáticamente las suscripciones de clientes desde `notification_events.json`.

### Variables de entorno

| Variable | Descripción | Default |
|---|---|---|
| `WEBHOOK_URL` | URL donde se entregan las notificaciones | `https://placeholder.webhook.url` |
| `WEBHOOK_HMAC_SECRET` | Clave secreta para firma HMAC-SHA256 | `cobre-default-secret-key` |
| `MONGODB_URI` | URI de conexión a MongoDB | `mongodb://localhost:27017/notification_db` |
| `KAFKA_BOOTSTRAP_SERVERS` | Servidores de Kafka | `localhost:9092` |

---

## API REST

Base URL: `http://localhost:8080`

Todos los endpoints requieren el header `X-Client-Id` con el ID del cliente.

| Método | Endpoint | Descripción |
|---|---|---|
| `GET` | `/notification_events` | Lista notificaciones con filtros opcionales (`status`, `from`, `page`, `size`) |
| `GET` | `/notification_events/{id}` | Detalle de una notificación específica |
| `POST` | `/notification_events/{id}/replay` | Reenvía una notificación con `status=FAILED` |

### Colección Postman

Importar el archivo `postman-collection.json` para tener todos los endpoints configurados.

---

## Probar la entrega de notificaciones

Publicar un evento en el topic `platform.events` desde Kafka UI (`http://localhost:8082`):

```json
{
  "event_id": "EVT999",
  "event_type": "credit_card_payment",
  "content": "Credit card payment received for $100.00",
  "client_id": "CLIENT001"
}
```

El Delivery Worker lo procesará automáticamente.

---

## Estructura del proyecto

```
src/
├── main/java/com/cobre/notification/
│   ├── domain/
│   │   ├── model/          ← entidades de dominio (sin dependencias de framework)
│   │   └── port/
│   │       ├── in/         ← puertos de entrada (interfaces de use cases)
│   │       └── out/        ← puertos de salida (interfaces de repositorios y clientes)
│   ├── application/
│   │   └── usecase/        ← lógica de negocio
│   └── infrastructure/
│       ├── adapter/
│       │   ├── in/
│       │   │   ├── kafka/  ← Kafka consumer
│       │   │   └── rest/   ← REST controllers + DTOs
│       │   └── out/
│       │       ├── persistence/ ← MongoDB repositories + adapters
│       │       ├── http/        ← WebClient para el webhook
│       │       ├── sdk/         ← Client SDK adapter
│       │       └── kafka/       ← Kafka producers (DLQ, replay)
│       ├── config/         ← configuración (Kafka, MongoDB, WebClient)
│       └── loader/         ← DataLoader de notification_events.json
└── test/                   ← 35 tests unitarios
```

---

## Tests

```bash
mvn test
```

**35 tests** cubriendo:
- Use cases: `DeliverWebhookUseCase`, `GetNotificationUseCase`, `QueryNotificationsUseCase`, `ReplayNotificationUseCase`
- Infraestructura: `PlatformEventConsumer`, `NotificationEventController`

---

## Documentación

La carpeta `docs/` contiene:

| Archivo | Descripción |
|---|---|
| `presentacion.html` | Documentación técnica completa con diagramas C4, secuencia, decisiones arquitectónicas, resiliencia, observabilidad y seguridad OWASP |
| `diagramas-c4.md` | Diagramas C4 en PlantUML (Context, Container, Component) |
| `diagramas-secuencia.md` | Diagramas de secuencia de los flujos principales |
| `diagrama-1-entrega-webhook.md` | Decisiones técnicas detalladas del flujo de entrega |
| `*.png` | Diagramas C4 exportados |
