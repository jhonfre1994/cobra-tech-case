# Diagrama 1 — Entrega de notificación al webhook
## Decisiones técnicas y arquitectónicas

---

## 1. Stack tecnológico — Comparativa y justificación

### ¿Qué es el Replay?

El **replay** es la capacidad de volver a procesar un evento que ya ocurrió en el pasado. En este sistema tiene dos niveles:

**Replay a nivel de Kafka:** Kafka almacena los eventos en un log inmutable con retención configurable (por defecto 7 días). Esto permite que el Notification Service retroceda su posición de lectura (offset) y reprocese eventos anteriores. Es útil para recuperarse de una caída masiva del servicio o para reprocesar un lote de eventos que fallaron por un bug en el código.

**Replay a nivel de API (`POST /replay`):** El cliente puede solicitar el reenvío de una notificación específica que quedó en estado `FAILED`. El Notification Service retoma ese evento, resetea su estado a `PENDING` y reintenta la entrega al webhook. Esto le da autonomía al cliente para recuperarse de fallos sin depender del equipo de soporte de Cobre.


El offset es simplemente un número que indica la posición de lectura del consumidor dentro de un topic de Kafka. Como el índice de una página en un libro.

---

### Message Broker: Apache Kafka

| | Kafka | RabbitMQ | AWS SQS |
|---|---|---|---|
| **Persistencia** | Log inmutable, retención configurable | Mensajes se borran al consumir | Mensajes se borran al consumir |
| **Replay de eventos** | Sí — se puede releer desde cualquier offset | No | No |
| **Throughput** | Millones de eventos/seg | Miles de eventos/seg | Miles de eventos/seg |
| **Ordenamiento** | Garantizado por partición | No garantizado | No garantizado |
| **Escalabilidad** | Horizontal — particiones y consumer groups | Limitada | Gestionada por AWS |
| **Vendor lock-in** | Ninguno | Ninguno | Alto (AWS) |
| **DLQ nativo** | Sí — topic separado | Sí | Sí |

**Glosario de características:**

- **Persistencia:** Si el broker guarda los mensajes en disco después de que fueron consumidos. Kafka los retiene durante el período configurado independientemente de si fueron leídos, lo que permite replay. RabbitMQ y SQS los eliminan una vez consumidos.
- **Replay de eventos:** Capacidad de volver a leer mensajes ya procesados. Kafka mantiene un offset por consumidor que puede moverse hacia atrás en el tiempo. Fundamental para recuperación ante fallos masivos.
- **Throughput:** Cantidad de mensajes que el broker puede procesar por segundo. Kafka está optimizado para escritura y lectura secuencial en disco, alcanzando millones de eventos por segundo. RabbitMQ y SQS tienen límites mucho menores.
- **Ordenamiento:** Garantía de que los mensajes se entregan en el mismo orden en que fueron publicados. Kafka lo garantiza dentro de una partición. RabbitMQ y SQS no lo garantizan en todos los escenarios.
- **Partición:** Subdivisión de un topic que permite procesar eventos en paralelo. Cada partición es procesada por un consumidor independiente. El ordenamiento solo se garantiza dentro de la misma partición — todos los eventos de un mismo cliente se envían a la misma partición usando el `client_id` como clave, garantizando que sus notificaciones lleguen en orden.
- **Escalabilidad:** Capacidad de crecer horizontalmente para manejar más carga. Kafka escala mediante particiones — más particiones permiten más consumidores en paralelo. RabbitMQ tiene limitaciones para escalar horizontalmente.
- **Vendor lock-in:** Dependencia de un proveedor específico. SQS solo funciona en AWS — migrar a otro cloud implica reescribir la integración. Kafka y RabbitMQ son agnósticos del cloud.
- **DLQ nativo:** Soporte para Dead Letter Queue sin configuración adicional. Los tres brokers lo soportan, pero en Kafka se implementa como un topic separado con total control sobre su comportamiento.

**Por qué Kafka:** El sistema necesita procesar eventos de múltiples servicios de la plataforma (pagos, cuentas, transacciones) con alto volumen. Kafka garantiza que si el Notification Service cae, los eventos no se pierden y se pueden releer desde donde quedó. El replay nativo de Kafka es fundamental para la feature de `POST /replay`. RabbitMQ no soporta replay, y SQS genera dependencia de AWS.

---

### Base de datos: MongoDB

| | MongoDB ✅ | PostgreSQL | DynamoDB |
|---|---|---|---|
| **Modelo de datos** | Documental — JSON nativo | Relacional — tablas y filas | Clave-valor / documental |
| **Relaciones** | No necesarias | JOINs disponibles | No soporta JOINs |
| **Velocidad de lectura** | Muy alta — documentos completos | Alta con índices | Alta (pero costosa) |
| **Índice único** | Sí — sobre `event_id` | Sí | GSI (costo extra) |
| **Filtros combinados** | Índices compuestos | Índices compuestos | GSI por cada combinación |
| **JSON nativo** | Sí — esquema flexible | JSONB (binario) | Sí |
| **Vendor lock-in** | Ninguno | Ninguno | Alto (AWS) |

**Glosario de características:**

- **Modelo de datos:** Cómo se organiza la información. MongoDB almacena cada notificación como un documento JSON completo — no hay tablas ni filas, cada evento es una unidad independiente con todos sus datos. No se necesitan JOINs porque toda la información del evento está en un solo documento.
- **Relaciones:** Necesidad de conectar datos de múltiples entidades. Las notificaciones no tienen relaciones — cada documento es autónomo. Elegir PostgreSQL solo para tener JOINs disponibles sería over-engineering.
- **Velocidad de lectura:** MongoDB lee documentos completos de una sola operación. Al no necesitar JOINs ni reconstruir datos de múltiples tablas, la lectura es más directa y rápida.
- **Índice único:** Garantía a nivel de base de datos de que no existen dos documentos con el mismo valor en un campo. El índice único en `event_id` hace que MongoDB rechace automáticamente un INSERT duplicado — la idempotencia queda garantizada a nivel de DB sin lógica adicional.
- **Filtros combinados:** MongoDB soporta índices compuestos `{ client_id: 1, created_at: -1, delivery_status: 1 }` que cubren exactamente los patrones de query de la API de autoservicio.
- **JSON nativo:** El payload de cada evento es JSON variable — diferentes tipos de eventos tienen diferentes estructuras. MongoDB almacena esto nativamente sin serialización.

**Por qué MongoDB:** Las notificaciones son documentos autocontenidos sin relaciones entre sí. MongoDB es más rápido en lectura para este patrón, el JSON del payload se almacena nativamente, y el índice único en `event_id` resuelve la idempotencia a nivel de base de datos. No hay ninguna razón para usar un modelo relacional cuando no hay relaciones.

---

### Validación de suscripciones: Subscription SDK

La validación de suscripciones **no usa cache**. Se consume directamente desde la fuente de verdad a través de un SDK interno incluido como dependencia en el proyecto Spring Boot.

**¿Por qué no cachear las suscripciones?**

- Los datos de suscripción son información sensible del cliente — cachearlos fuera de la fuente de verdad introduce riesgo de usar datos desactualizados.
- Una suscripción cancelada minutos antes de que llegue un evento debe ser respetada de inmediato. Con cache podría seguir entregándose durante el TTL.
- La fuente de verdad garantiza que siempre se toma la decisión correcta.

**¿Qué es el Subscription SDK?**

Una librería Java incluida como dependencia Maven/Gradle en el proyecto. Encapsula toda la lógica de conexión y autenticación con el servicio de suscripciones de Cobre. Desde el Notification Service se usa como:

```java
boolean subscribed = subscriptionSdk.isSubscribed(clientId, eventType);
```

**Idempotencia sin Redis**

Con MongoDB, la idempotencia se resuelve a nivel de base de datos mediante un **índice único en `event_id`**:

```
MongoDB unique index: { event_id: 1 }

INSERT evento duplicado → DuplicateKeyException → descartado automáticamente
```

No se necesita Redis para este propósito — MongoDB garantiza la unicidad sin lógica adicional en la aplicación.

---

### HTTP Client para webhooks: WebClient (Reactor)

| | WebClient | RestTemplate | Feign |
|---|---|---|---|
| **Modelo de ejecución** | Reactivo / non-blocking | Bloqueante | Bloqueante |
| **Concurrencia** | Alta — un thread maneja N requests | Un thread por request | Un thread por request |
| **Integración Resilience4j** | Sí | Sí | Sí |
| **Soporte Spring Boot 3** | Recomendado | Deprecado | Requiere dependencia extra |

**Glosario de características:**

- **Modelo de ejecución:** Cómo el cliente maneja las llamadas HTTP. En el modelo bloqueante (RestTemplate, Feign), el thread queda suspendido esperando la respuesta del servidor — no puede hacer nada más mientras espera. En el modelo reactivo (WebClient), el thread no se bloquea — registra un callback y queda libre para atender otras solicitudes mientras espera la respuesta.
- **Concurrencia:** Cantidad de llamadas HTTP simultáneas que el cliente puede manejar. Con RestTemplate y un pool de 200 threads, el máximo son 200 notificaciones concurrentes. Con WebClient, un pool pequeño de threads puede manejar miles de notificaciones concurrentes porque ninguno bloquea esperando.
- **Integración Resilience4j:** Compatibilidad nativa con los patrones de resiliencia (retry, circuit breaker). Los tres clientes la soportan, pero WebClient permite aplicarlos de forma reactiva sin bloquear threads durante los tiempos de espera del backoff.
- **Soporte Spring Boot 3:** RestTemplate fue marcado como deprecado en Spring 5 y no recibe nuevas funcionalidades. Spring Boot 3 recomienda explícitamente WebClient como su reemplazo.

**Por qué WebClient:** El sistema puede tener miles de notificaciones pendientes de entrega simultáneamente hacia el webhook configurado. Con RestTemplate, cada llamada bloquea un thread hasta recibir respuesta — bajo alta carga, el pool de threads se agota. WebClient con modelo reactivo permite manejar miles de conexiones concurrentes con un número reducido de threads, lo que se traduce en mejor uso de recursos y mayor throughput.

---

### Resiliencia: Resilience4j

| | Resilience4j | Hystrix | Polly (.NET) |
|---|---|---|---|
| **Mantenimiento activo** | Sí | No (deprecated) | Sí (.NET only) |
| **Compatibilidad Spring Boot 3** | Integración nativa | No compatible | No aplica |
| **Modelo de ejecución** | Funcional / no bloqueante | Bloqueante | No aplica |
| **Patrones soportados** | CB, Retry, RateLimiter, Bulkhead, TimeLimiter | CB, Retry | CB, Retry, RateLimiter |

**Glosario de características:**

- **Mantenimiento activo:** Si la librería recibe actualizaciones, correcciones de seguridad y nuevas funcionalidades. Hystrix fue puesto en modo mantenimiento por Netflix en 2018 — no recibe nuevas funcionalidades ni correcciones de bugs. Usar una librería sin mantenimiento activo es un riesgo de seguridad y compatibilidad.
- **Compatibilidad Spring Boot 3:** Spring Boot 3 requiere Java 17+ y Jakarta EE. Hystrix no es compatible con esta versión. Resilience4j tiene un starter oficial para Spring Boot 3 con autoconfiguración.
- **Modelo de ejecución:** Hystrix ejecuta cada comando en un thread separado (modelo bloqueante), lo que añade overhead de cambio de contexto. Resilience4j es funcional — decora las llamadas sin crear threads adicionales, compatible con el modelo reactivo de WebClient.
- **Patrones soportados:** Conjunto de patrones de resiliencia disponibles. CB = Circuit Breaker, Retry = reintentos con backoff, RateLimiter = límite de llamadas por tiempo, Bulkhead = aislamiento de recursos, TimeLimiter = timeout configurable. Resilience4j es el único que soporta los cinco patrones, que son los necesarios para una entrega de webhooks robusta.

**Por qué Resilience4j:** Hystrix fue deprecado por Netflix en 2018 y no es compatible con Spring Boot 3. Resilience4j es su sucesor directo, tiene integración nativa con Spring Boot 3 y soporta todos los patrones de resiliencia necesarios con un modelo funcional que se alinea con WebClient reactivo.

---

## 2. Apache Kafka — DLQ (Dead Letter Queue)

### ¿Qué es Kafka?

Kafka es un sistema de mensajería distribuida basado en un **log de eventos inmutable**. Los productores publican eventos en **topics** y los consumidores los leen de forma independiente, manteniendo su propio offset (posición de lectura). Esto garantiza que:

- Los eventos **no se pierden** aunque el consumidor esté caído
- Múltiples consumidores pueden leer el mismo evento de forma independiente
- Los eventos se pueden **releer** desde cualquier punto del historial

### Topics en este sistema

```
platform.events          → eventos generados por la plataforma
platform.events.dlq      → eventos que fallaron definitivamente
```

### ¿Qué es el DLQ?

El Dead Letter Queue es un **topic separado de Kafka** donde se publican los eventos que no pudieron ser procesados exitosamente después de agotar todos los reintentos o que recibieron un error no recuperable (4xx).

### ¿Qué contiene cada mensaje en el DLQ?

```json
{
  "notification_event_id": "abc-123",
  "client_id": "client-xyz",
  "webhook_url": "https://webhook.cobre.com/notify",
  "payload": { "event_type": "balance_update", "amount": 1000 },
  "failure_reason": "400 Bad Request",
  "retry_count": 0,
  "failed_at": "2024-01-15T10:30:00Z"
}
```

### ¿Quién consume el DLQ y para qué?

| Consumidor | Propósito |
|---|---|
| **Sistema de alertas** | Detecta acumulación de mensajes en el DLQ y notifica al equipo de operaciones |
| **Dashboard interno** | Permite al equipo de soporte ver qué clientes tienen entregas fallidas |
| **Self-service API** | Cuando el cliente llama `POST /replay`, el Notification Service retoma el evento del DLQ y reintenta la entrega |

### Diferencia entre error 4xx y 5xx en el DLQ

- **4xx**: El evento va directo al DLQ sin reintentos. El problema está en el request (URL incorrecta, payload malformado) — reintentar el mismo request produciría el mismo error.
- **5xx / timeout**: Se aplican reintentos con backoff. Solo va al DLQ si se agotan los reintentos — el problema es transitorio en el servidor del cliente.

---

## 3. Métodos de resiliencia implementados

### 3.1 Exponential Backoff con Jitter

**¿Qué es?** Estrategia de reintento donde el tiempo de espera entre intentos se duplica en cada fallo, más un valor aleatorio (jitter).

**Tiempos de espera:**
```
Intento 1 → espera 1s  + jitter aleatorio (0-500ms)
Intento 2 → espera 2s  + jitter
Intento 3 → espera 4s  + jitter
Intento 4 → espera 8s  + jitter
Intento 5 → espera 16s + jitter
```

**¿Por qué el jitter?** Sin jitter, si múltiples eventos fallan al mismo tiempo (por ejemplo, el webhook endpoint no está disponible brevemente), todos los reintentos llegan exactamente al mismo tiempo y pueden volver a saturar el servidor. El jitter distribuye los reintentos en el tiempo, reduciendo la presión sobre el webhook endpoint configurado.

**¿Por qué no reintentar indefinidamente?** Después de 5 intentos (~31 segundos acumulados), es señal de un problema persistente que no se resolverá solo. Continuar reintentando consumiría recursos sin resultado.

---

### 3.2 Idempotency Key

**¿Qué es?** Un identificador único (`event.id`) que previene procesar el mismo evento más de una vez.

**¿Por qué es necesario?** Kafka garantiza entrega *at-least-once* — bajo ciertas condiciones (crash del consumidor después de procesar pero antes de confirmar el offset), el mismo mensaje puede ser entregado más de una vez. Sin idempotency key, el cliente recibiría la misma notificación duplicada.

**Implementación en dos capas:**
1. **Redis** (TTL=7 días) — lookup rápido en memoria, cubre la mayoría de los casos
2. **PostgreSQL** (fallback) — fuente de verdad cuando Redis no tiene la key

**¿Por qué TTL=7 días?** Kafka tiene una retención de mensajes de 7 días por defecto. Después de ese tiempo, Kafka no puede re-entregar el mensaje, por lo que la key de idempotencia ya no cumple ninguna función y puede liberarse.

---

### 3.3 Persistencia de estado en PostgreSQL

**¿Qué es?** Cada evento tiene su estado persistido en base de datos desde el momento en que se crea (`PENDING`) hasta su resolución (`DELIVERED` o `FAILED`).

**¿Por qué es un mecanismo de resiliencia?** Si el Notification Service cae durante el proceso de entrega, el estado `PENDING` en PostgreSQL es la señal de que el evento fue recibido pero no completado. Al reiniciar, el idempotency check detecta el estado `PENDING` y retoma la entrega desde donde quedó, utilizando el `retry_count` guardado para continuar con el backoff correcto.

**Optimización — writes mínimos a PostgreSQL:**
- `INSERT PENDING` → único write al inicio
- `retry_count` → se acumula en memoria durante los reintentos, sin tocar la DB
- `UPDATE DELIVERED / FAILED + retry_count` → único write al finalizar

Esto reduce los writes de **N+2** a **2** por evento, independientemente del número de reintentos.

---

### 3.4 Kafka como buffer de eventos

**¿Qué es?** Kafka retiene los eventos en el topic durante el período de retención configurado (7 días por defecto), independientemente de si el consumidor está activo o no.

**¿Por qué es un mecanismo de resiliencia?** Si el Notification Service cae completamente (deploy, crash, mantenimiento), los eventos publicados durante la caída no se pierden. Al volver, el servicio retoma la lectura desde el último offset confirmado y procesa los eventos acumulados.

---

## 4. Métodos de recuperación

### 4.1 Implementados

| Mecanismo | Escenario que cubre |
|---|---|
| **Idempotency check con estado PENDING** | Servicio cae a mitad de una entrega — al reiniciar retoma desde donde quedó |
| **DLQ** | Eventos fallidos preservados para análisis, alertas y replay manual |
| **POST /replay** | El cliente puede reintentar manualmente una notificación con status FAILED |
| **Kafka offset management** | Caída total del servicio — al reiniciar procesa los eventos acumulados en el topic |

### 4.2 Mejoras posibles

| Mecanismo | Beneficio | Complejidad |
|---|---|---|
| **Circuit Breaker (Resilience4j)** | Si el webhook endpoint falla repetidamente, se deja de llamar temporalmente para no bloquear threads ni acumular reintentos. Después de un tiempo, se intenta de nuevo automáticamente. | Media |
| **Rate Limiter** | Evita enviar demasiadas notificaciones por segundo al webhook endpoint, previniendo saturar el servidor receptor. | Media |
| **Replay masivo desde DLQ** | Herramienta interna para que operaciones pueda reintentar todos los eventos fallidos de un rango de tiempo sin hacerlo uno a uno. | Alta |
| **Webhook health check** | Antes de reintentar, verificar si el webhook endpoint está disponible. Evita acumular reintentos contra un servidor que se sabe caído. | Media |
| **Alertas por cliente** | Si un cliente acumula más de N fallos en una ventana de tiempo, notificar proactivamente al equipo de soporte antes de que el cliente se queje. | Baja |

---

## 5. Redis vs cache en memoria — Decisión en detalle

### El problema con la cache en memoria (Caffeine, Guava Cache)

En un entorno de Kubernetes con múltiples instancias del Notification Service, cada instancia tiene su **propio espacio de memoria aislado**:

```
Instancia A (pod 1) → cache local: { event-123: DELIVERED }
Instancia B (pod 2) → cache local: {}  ← no sabe nada del evento 123
Instancia C (pod 3) → cache local: {}  ← no sabe nada del evento 123
```

Si Kafka re-entrega el evento `event-123` y llega a la Instancia B, el idempotency check local no encuentra nada → procesa el evento nuevamente → el cliente recibe una notificación duplicada.

### La solución con Redis (cache centralizado)

```
Instancia A → Redis: set(event-123, DELIVERED)
Instancia B → Redis: get(event-123) → DELIVERED → descarta
Instancia C → Redis: get(event-123) → DELIVERED → descarta
```

Todas las instancias comparten el mismo Redis, garantizando consistencia sin importar cuál instancia consuma el mensaje.

### Cuándo sí tiene sentido usar cache en memoria

La cache en memoria (Caffeine) sí aplica para las **suscripciones**, siempre que sea como un segundo nivel de cache:

```
Instancia A → Caffeine local: { client-xyz:balance_update: true }
```

Las suscripciones cambian con poca frecuencia y tener una cache local por instancia reduce la carga sobre Redis. La URL del webhook no se almacena en cache — viene de configuración del sistema (`application.yml` / variable de entorno). El peor caso es que una instancia use una suscripción levemente desactualizada por unos segundos hasta que expire el TTL local — aceptable para este caso de uso.

### Trade-off: Redis agrega complejidad operacional

Redis es un servicio adicional que hay que operar, monitorear y hacer resiliente (Redis Sentinel o Redis Cluster para alta disponibilidad). Para un sistema de una sola instancia, la cache en memoria sería suficiente. La decisión de usar Redis se justifica únicamente porque el sistema debe escalar horizontalmente con múltiples instancias.
