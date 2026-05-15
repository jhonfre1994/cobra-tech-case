# Uso de Inteligencia Artificial — Claude Code

Este documento describe cómo se utilizó Claude Code (Anthropic) como herramienta de apoyo
durante el desarrollo de esta prueba técnica, incluyendo los casos donde se tomaron
decisiones propias que difirieron o ajustaron las sugerencias de la IA.

---

## Herramienta utilizada

**Claude Code** — CLI de Anthropic integrado en el editor.
Modelo: Claude Sonnet 4.6 (1M context)

---

## Casos de uso donde se utilizó IA

### 1. Generación de documentación técnica
- Creación del HTML de presentación con diagramas C4 y de secuencia
- Estructura inicial de los documentos de decisiones arquitectónicas
- Comparativas de tecnologías (Kafka vs RabbitMQ, MongoDB vs PostgreSQL, etc.)
- README del repositorio

**Mi participación:** definí el formato, la estructura y el nivel de detalle.
Revisé y ajusté cada sección para que reflejara mis decisiones reales.

---

### 2. Scaffolding del proyecto Spring Boot
- Estructura inicial de carpetas en arquitectura hexagonal
- `pom.xml` con las dependencias identificadas previamente
- Configuración del `docker-compose.yml`
- `logback-spring.xml` para logs estructurados

**Mi participación:** ya tenía clara la arquitectura y las tecnologías antes de pedirle
a la IA que generara la estructura. La IA aceleró la creación del boilerplate.

---

### 3. Implementación de código
- Clases de dominio, puertos y adaptadores
- Use cases con lógica de negocio
- Tests unitarios con JUnit 5 y Mockito

**Mi participación:** revisé cada clase generada, identifiqué errores de diseño
y tomé decisiones que la IA no habría tomado sola (ver sección de decisiones propias).

---

### 4. Diagramas C4 y de secuencia
- PlantUML para los diagramas C4
- Formato websequencediagrams para los diagramas de secuencia

**Mi participación:** definí los actores, los flujos y las interacciones.
La IA generó el código de los diagramas basándose en mis descripciones.

---

### 5. Análisis de seguridad OWASP
- Identificación de vulnerabilidades relevantes para el sistema
- Documentación de mitigaciones

**Mi participación:** seleccioné cuáles vulnerabilidades eran realmente relevantes
para esta arquitectura específica y decidí cuáles implementar vs. solo documentar.

---

## Decisiones que tomé y que difirieron de las sugerencias de la IA

Estas son decisiones donde tuve una perspectiva diferente a la propuesta inicial:

---

### No cachear las suscripciones de clientes

La IA inicialmente propuso usar Redis para cachear las suscripciones.
**Mi decisión:** eliminar el cache por completo para las suscripciones.

**Razonamiento propio:** los datos de suscripción son información sensible del cliente.
Cachearlos introduce el riesgo de entregar notificaciones a clientes que ya cancelaron
su suscripción. La corrección y seguridad del dato tienen prioridad sobre la velocidad.

---

### Cambiar PostgreSQL por MongoDB

La IA propuso PostgreSQL como base de datos principal.
**Mi decisión:** usar MongoDB.

**Razonamiento propio:** las notificaciones son documentos autocontenidos sin relaciones
entre entidades. Usar un modelo relacional cuando no hay relaciones es over-engineering.
MongoDB es más natural para este patrón de datos.

---

### Dos servicios independientes en producción

Durante el diseño, identifiqué que el Delivery Worker nunca debería estar expuesto
a internet mientras que la Self-Service API sí.
**Mi decisión:** separar en dos servicios para producción.

**Razonamiento propio:** no es solo una decisión de escalado — es una decisión de
seguridad. Un Worker interno con acceso a Kafka, MongoDB y el Subscription Service
no debe estar en la misma red que los clientes externos.

---

### Usar el mismo topic de Kafka para replay

La IA propuso un topic separado `notification.replay.requested` para el replay.
**Mi decisión:** reutilizar el topic `platform.events` con un flag `isReplay=true`.

**Razonamiento propio:** Cobre ya es una plataforma event-driven. Agregar un topic
adicional para replay incrementa la complejidad operacional sin beneficio real.
El Delivery Worker ya consume de `platform.events` — puede manejar ambos tipos
con un flag en el payload.

---

### Historial de intentos (attempts array)

La IA propuso inicialmente solo un campo `replayCount`.
**Mi decisión:** implementar un array `attempts` con el historial completo.

**Razonamiento propio:** para auditoría y soporte, necesito saber exactamente qué
pasó en cada intento — qué código HTTP respondió, cuántos reintentos tuvo, qué
respondió el webhook. Un simple contador no da esa visibilidad.


## Errores identificados y corregidos durante la revisión

Durante la revisión del código generado por la IA identifiqué y corregí:

- **Campo `delivery_date` faltante**: el modelo de dominio no incluía el campo
  `delivery_date` del JSON original. Lo detecté al revisar el mapeo.

- **Renombre incorrecto de `content` a `payload`**: la IA renombró el campo
  sin justificación de negocio. Corregí para mantener la consistencia con el JSON original.
---

## Conclusión

La IA fue una herramienta que aceleró significativamente el desarrollo,
especialmente en la generación de boilerplate, documentación y tests.
Sin embargo, las decisiones arquitectónicas clave, la revisión crítica del código
y la identificación de problemas fueron resultado de mi propio análisis técnico.

El valor no estuvo en dejar que la IA diseñara el sistema,
sino en saber **qué pedirle**, **cuándo cuestionar sus sugerencias**
y **cómo dirigir el resultado** hacia una solución coherente con los requerimientos reales.
