# Escalabilidad del Seller Dashboard

## 1. Estado actual

El sistema es un monolito Spring Boot con un frontend React/Vite separado, respaldado por una base de datos relacional única. El modelo es multi-tenant: todas las tablas de negocio están particionadas lógicamente por `seller_id`. El challenge corre sobre H2 en memoria; el documento asume PostgreSQL en producción.

```mermaid
flowchart LR
    subgraph Clients
        FE[Frontend React/Vite]
        Buyer[Buyer público sin auth]
    end

    subgraph Backend["Backend Spring Boot (monolito, instancia única)"]
        API[Controllers REST]
        Cache["Caffeine Cache (revenueMetrics)\nin-memory, por instancia"]
        RateLimiters["LoginRateLimiter / BuyerQuestionRateLimiter\nConcurrentHashMap in-memory"]
        Job["QuestionNotificationJob\n@Scheduled, sin lock"]
    end

    DB[(Base relacional\nH2 en el challenge, PostgreSQL en producción\nseller_id en cada tabla)]

    FE -->|JWT| API
    Buyer -->|sin auth| API
    API --> Cache
    API --> RateLimiters
    API --> DB
    Job --> DB
    Cache -.->|lee si hay miss| DB
```

Se detectaron los siguientes cuellos de botella:
- [QuestionController.listPendingQuestions](../backend/src/main/java/com/hackerrank/challenge/controller/QuestionController.java) (`/api/questions`) y [OpsQuestionController.listGlobalQueue](../backend/src/main/java/com/hackerrank/challenge/controller/OpsQuestionController.java) (`/api/ops/questions`), resueltos en `QuestionService`: traen los 30 días de preguntas a memoria y paginan en Java en lugar de en la base.
- `OrderController.listOrders` (`/api/orders`), vía `OrderRepository.findPageBySeller` y `OrderRepository.countBySeller`: usa `LIKE` con `LOWER()` en 3 columnas (no aprovecha índice) y ejecuta un `COUNT` completo en cada página.
- `OpsHealthService` (`/api/ops/sellers/health`): combina 4-5 agregaciones (vía `OpsHealthQueryRepository`) más la carga completa de preguntas abiertas, siempre en vivo, sin caché.
- `QuestionRepository.existsOpenWithNormalizedText`: usa `LOWER(TRIM())`, que no es sargable, y corre bajo el lock pesimista de `OrderRepository.findByIdForUpdate`.

Qué se rompe al pasar de una instancia a varias:
- `CacheConfig` (caché de revenue con Caffeine): cada instancia mantiene su propia caché en memoria, sin compartir entre réplicas.
- `LoginRateLimiter` y `BuyerQuestionRateLimiter`: los contadores viven en un `ConcurrentHashMap` en memoria, no se comparten entre instancias y se pierden en cada reinicio.
- `QuestionNotificationJob`: no tiene ningún lock, así que correría en paralelo en todas las instancias a la vez.
- `JwtKeyConfig`: si `APP_JWT_SECRET` no está configurada, cada instancia genera su propia clave de firma, y un token emitido por una instancia no es válido en otra.

## 2. Supuestos de carga (son supuestos, no están medidos)
| Métrica | Valor |
|---|---|
| Sellers activos | 100.000 |
| Órdenes por día | 5 M |
| Preguntas por día | 1 M |
| Lectura / escritura | 20:1 |
| Pico (Hot Sale) | x5 a x10 |

## 3. Optimizaciones básicas

- Paginar y ordenar directamente en la base con cursor, en vez de traer todo a memoria, siguiendo el mismo patrón que ya usa `OrderRepository.findPageBySeller`. Aplica a `QuestionService` (endpoints `/api/questions` y `/api/ops/questions`).
- Para `/api/questions`: reemplazar el índice actual `idx_questions_seller_created (seller_id, created_at)` de `V2__domain_schema.sql` por `(seller_id, status, created_at)`. Es mejor reemplazarlo que sumar uno nuevo, porque cada índice extra encarece las escrituras.
- Para `/api/ops/questions`: como es global y no filtra por seller, un índice que empieza por `seller_id` no le sirve. Para ese caso va un índice parcial `(created_at) WHERE status = 'OPEN'`.
- En `OrderController.listOrders` (`OrderRepository.countBySeller`): reemplazar el `COUNT` total por un simple `hasNext`, y migrar la búsqueda de texto a `pg_trgm` para aprovechar índice.
- En `QuestionRepository.existsOpenWithNormalizedText`: agregar una columna de texto normalizado indexada para el chequeo de duplicados, evitando el `LOWER(TRIM())` no sargable.
- Agregar ShedLock a `QuestionNotificationJob` como arreglo rápido para evitar ejecuciones concurrentes entre instancias.
- La autenticación ya es stateless: `SecurityConfig` usa `SessionCreationPolicy.STATELESS` y JWT firmado con clave simétrica (`JwtKeyConfig`), sin sesiones en el servidor. Para que esto se cumpla con varias instancias, `APP_JWT_SECRET` tiene que ser obligatoria y compartida (por variable de entorno o un gestor de secretos). El único estado en memoria que queda es el caché de revenue y los rate limiters, que se resuelven en la sección 4. Con eso resuelto, el backend puede escalar horizontalmente detrás de un balanceador.

## 4. Caché con Redis

- `MetricsService` / `CacheConfig`: mantener la misma lógica de caché de revenue, pero con clave `metrics:revenue:{sellerId}` en Redis, TTL de 5 minutos, compartido entre instancias.
- `LoginRateLimiter` y `BuyerQuestionRateLimiter`: mover el contador a Redis con expiración, implementando una ventana deslizante.
- `MetricsService.questionMetrics` (`/api/metrics/questions`): agregar TTL corto (30 s) con invalidación al crear o responder una pregunta.
- Riesgos: stampede al expirar claves calientes; si Redis cae, la caché vuelve a consultar la base directamente, y hay que decidir si el rate limit deja pasar o bloquea las requests (en el login, debería bloquear).

## 5. Mensajería con Kafka

- Eventos a publicar: `QuestionCreated`, `QuestionAnswered`, `QuestionStatusChanged`, `OrderStatusChanged`.
- Clave de partición: `sellerId`, para garantizar orden por seller.
- Consumidores:
  - Notificaciones: un consumidor de eventos reemplaza el polling que hoy hace `QuestionNotificationJob` sobre las notificaciones fallidas. Los reintentos pasan al consumidor y lo que falla de forma definitiva va a una DLQ. La idempotencia por `(question_id, channel, level)` que ya implementa `NotificationService` se reutiliza tal cual.
  - Proyección de salud por seller: una tabla precalculada que alimenta a `OpsHealthService` (`/api/ops/sellers/health`).
  - Invalidación de caché.
- La reevaluación del score de preguntas abiertas (`QuestionReevaluationService`) no se puede disparar con eventos, porque el escalamiento depende del paso del tiempo y no de una acción. Esa parte sigue como job programado, protegido con ShedLock para que corra en una sola instancia.
- Patrón outbox en `QuestionService.createQuestion`: hoy el evento de escalamiento se publica con `ApplicationEventPublisher`, en memoria, y se pierde si la instancia cae después del commit. Con outbox, la pregunta y el evento se guardan en la misma transacción y un relay los publica en Kafka.
- Entrega at-least-once, con consumidores idempotentes.

## 6. Observabilidad

- p95/p99 por endpoint y uso del pool de conexiones.
- Hit ratio de Redis y rechazos del rate limit.
- Consumer lag, tamaño de la DLQ y notificaciones fallidas.

## 7. Roadmap por fases

- Fase 0: optimizaciones de la sección 3, incluido ShedLock.
- Fase 1, al pasar a más de una instancia: `APP_JWT_SECRET` obligatoria y compartida, y Redis para el caché de revenue y los rate limiters.
- Fase 2, cuando las notificaciones acumulen más de 5 minutos de atraso o el p95 de `/api/ops/sellers/health` supere los 500 ms: Kafka, outbox y las proyecciones.
- Fase 3, cuando el p95 de `/api/orders` con búsqueda supere los 300 ms: Elasticsearch para órdenes y réplicas de lectura.

## 8. Trade-offs y deuda técnica

- Consistencia eventual: el panel de salud puede quedar atrasado por segundos.
- Más infraestructura para operar y monitorear (Redis, Kafka, el relay del outbox).
- Deuda técnica: el score de preguntas se calcula en código, lo que impide ordenar por prioridad directamente en la base.
- Deuda técnica: los rate limiters pierden su estado en cada reinicio hasta que se migren a Redis.