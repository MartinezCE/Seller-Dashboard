# Backend Architecture Audit — Seller Dashboard (Mercado Libre Challenge)

**Fecha**: 2026-12-13
**Alcance**: `backend/src/main/java/com/hackerrank/challenge/**`, `backend/src/main/resources/**`, `backend/src/test/java/**`, `backend/build.gradle`.
**Método**: lectura completa de todas las clases de producción y de test, ejecución real de la suite (`gradle test`), inspección de migraciones Flyway, y `git ls-files` para verificar archivos versionados. No se modificó código, configuración ni migraciones **en la fase de auditoría** (ver §0 para la remediación aprobada posteriormente).
**Referencias usadas**: [BACKEND_GUIDELINES.md](../BACKEND_GUIDELINES.md) (criterio solicitado), [AGENTS.md](../AGENTS.md) y [seller-dashboard-meli-PLAN.md](../seller-dashboard-meli-PLAN.md) (fuente de verdad del proyecto).

---

## 0. Estado de remediación (actualizado tras aprobación parcial del usuario)

El usuario aprobó **solo 4 de los 9 hallazgos** para remediación inmediata. El resto queda sin tocar, documentado en sus secciones originales (§5).

| Punto | Estado | Resumen |
|---|---|---|
| **H-1** — `unresolved=false` ignorado | ✅ **Corregido y verificado** | Test nuevo escrito primero (`unresolvedFalseIncludesResolvedQuestionsWithinTheSameWindowAndSellerScope`), confirmado en rojo contra el código original, luego corregido y confirmado en verde. Ver detalle abajo. |
| **M-2** — código duplicado en `NotificationService` | ✅ **Corregido y verificado** | `evaluateAndNotify`/`notifyIfOpen` unificados sin cambiar comportamiento; `NotificationServiceTest` (6 tests) sigue en verde. |
| **L-1** — `MeController` accede a repository directamente | ✅ **Corregido** | Extraído `UserService#findAuthenticatedUser`; `MeController` ya no inyecta `AppUserRepository`. Además se agregó [MeControllerTest.java](../backend/src/test/java/com/hackerrank/challenge/controller/MeControllerTest.java), test dedicado para `GET /api/me` (antes solo cubierto indirectamente por `AuthControllerTest`). |
| **M-1** — mapeo manual de DTOs sin MapStruct | ✅ **Documentado (sin migrar)** | Nota agregada en [AGENTS.md](../AGENTS.md), sección "Convenciones de capas y errores", explicando por qué `QuestionResponse`/`SellerHealthResponse` se arman a mano a propósito. |
| **M-4** — `backend/bin/` parcialmente versionado en git | ✅ **Borrado del disco** | `backend/bin/` eliminado físicamente (`rm -rf`) en una segunda ronda de remediación, sin usar comandos de git y sin tocar `.gitignore` (sigue read-only). El archivo `backend/bin/main/application.properties` sigue **trackeado en el índice de git** (destrackearlo requiere `git rm --cached`, no solicitado/aprobado) pero ya no existe en el working tree — `git status` lo mostrará como eliminado. Ver detalle actualizado en §5 (M-4). |
| M-3, L-2, L-3, L-4 | ⏸ Sin tocar (no aprobados) | Quedan documentados en §5 tal como se reportaron originalmente. |

**Verificación final**: suite completa de backend (`gradle clean test`) corrida después de los cambios de esta segunda ronda — **125 tests, 0 fallidos, 0 errores, 0 omitidos**, `BUILD SUCCESSFUL`. Detalle en §9.

---

## 1. Resumen ejecutivo

El backend está **en muy buen estado** y cumple la enorme mayoría de las convenciones de `BACKEND_GUIDELINES.md`, `AGENTS.md` y el plan. Arquitectura por capas respetada estrictamente (controller → service → repository), Strategy pattern bien aplicado en scoring y notificaciones, multi-tenancy reforzada a nivel de esquema (FKs compuestas con `seller_id`, verificado por test real contra la base), manejo de errores centralizado en `ProblemDetail`, DTOs como records con Bean Validation, inyección 100% por constructor, Lombok limitado a `@Getter`/constructores (un único `@Setter` justificado).

Ejecuté la suite completa en el momento de la auditoría original: **122 tests, 0 fallos, 0 errores** (`gradle test`, `BUILD SUCCESSFUL`). Tras la primera ronda de remediación (§0) subió a 123 (1 test nuevo para H-1). Tras la segunda ronda (`MeControllerTest`, 2 tests nuevos) la suite quedó en **125 tests, 0 fallidos, 0 errores, 0 omitidos** sobre un `gradle clean test`; ver §9 para el detalle.

Se encontraron originalmente:
- **0 hallazgos Critical**
- **1 hallazgo High** (bug funcional real, aunque sin impacto actual porque el frontend siempre envía el mismo valor) — **✅ corregido, ver §0**
- **4 hallazgos Medium** — **1 corregido (M-2), 1 documentado sin migrar (M-1), 2 sin tocar (M-3, M-4)**
- **4 hallazgos Low** — **1 corregido (L-1), 3 sin tocar (L-2, L-3, L-4)**
- **1 conflicto a resolver con el usuario** (entre `BACKEND_GUIDELINES.md` y el estado real/documentado del proyecto respecto a `dto`/`mapper`) — **resuelto: el usuario decidió no migrar, documentar en AGENTS.md (M-1)**

Nada de lo encontrado comprometía el aislamiento multi-vendedor, la seguridad de autenticación/autorización, ni la integridad de los datos. El hallazgo High era un defecto funcional latente (parámetro ignorado), no una vulnerabilidad — ya corregido.

---

## 2. Conflicto detectado entre `BACKEND_GUIDELINES.md` y AGENTS.md/plan

**No se cuenta como incumplimiento**, como pediste; lo reporto para que decidas.

`BACKEND_GUIDELINES.md` (sección "Organización de paquetes") dice:

> Los paquetes `dto` y `mapper` se incorporan progresivamente desde los hitos 2 y 3.

En la realidad del proyecto (`AGENTS.md`, plan, y el código mismo), el paquete `dto` existe **desde el Hito 1** (ya en el AGENTS.md: *"dto/ # records de entrada/salida"* listado para el Hito 1) y se fue poblando en cada hito posterior. El paquete `mapper` aparece recién en el Hito 3 (`OrderMapper`, para Órdenes) y **nunca se volvió a usar** para `Question`/`SellerHealthResponse`/métricas: esas respuestas se construyen con `new XxxResponse(...)` manual dentro de los services (`QuestionService#toResponse`, `OpsHealthService#toRow`), no vía MapStruct.

Esto no contradice el plan (que dice "DTOs records + MapStruct" para Órdenes específicamente, Hito 3) ni AGENTS.md, pero sí es una diferencia respecto a lo que `BACKEND_GUIDELINES.md` parece asumir (que `mapper` se usa de forma consistente desde que existe). Lo trato como **hallazgo Medium** más abajo (M-1), no como incumplimiento del plan — el plan nunca exigió MapStruct para absolutamente todos los DTOs.

**Decisión del usuario**: no migrar. Se documentó en [AGENTS.md](../AGENTS.md) (sección "Convenciones de capas y errores") que `QuestionResponse`/`SellerHealthResponse` se arman a mano a propósito, porque combinan datos de múltiples fuentes (score/nivel calculados en runtime, agregaciones por seller) que no son un mapeo 1:1 de una sola entidad — ver M-1 en §5 para el detalle y la evidencia del cambio.

---

## 3. Evaluación general de la arquitectura

| Capa | Estado | Evidencia |
|---|---|---|
| `controller` | Cumple | 8 controllers, todos delegan a services, usan DTOs, sin acceso a repos. Ver §4.1. |
| `service` | Cumple (con 1 bug funcional) | Clases concretas, constructor injection, `@Transactional` correcto. Ver §4.2. |
| `repository` | Cumple | Spring Data JPA + queries explícitas, sin lógica de negocio. Ver §4.3. |
| `dto` | Cumple | Todos records, Bean Validation presente donde corresponde. Ver §4.4. |
| `mapper` | Parcial | Solo `OrderMapper` existe; el resto de DTOs se construye a mano. Ver M-1. |
| `domain` | Cumple | Entidades JPA correctas, Lombok limitado, FKs compuestas reales. Ver §4.5. |
| `service/scoring` | Cumple | Strategy pattern ejemplar, un criterio por clase. Ver §4.6. |
| `service/notification` | Cumple | Strategy + evento post-commit + idempotencia correcta. Ver §4.6. |
| `config` | Cumple | Security, CORS, JWT, correlación, cache, scheduling, todo coherente. Ver §4.7. |

---

## 4. Hallazgos por capa (con evidencia)

### 4.1 Controllers — **Cumple**

- Ningún controller contiene lógica de negocio ni accede a repositories directamente; todos delegan en un service inyectado por constructor. Verificado leyendo [AuthController.java](../backend/src/main/java/com/hackerrank/challenge/controller/AuthController.java), [OrderController.java](../backend/src/main/java/com/hackerrank/challenge/controller/OrderController.java), [QuestionController.java](../backend/src/main/java/com/hackerrank/challenge/controller/QuestionController.java), [BuyerQuestionController.java](../backend/src/main/java/com/hackerrank/challenge/controller/BuyerQuestionController.java), [OpsQuestionController.java](../backend/src/main/java/com/hackerrank/challenge/controller/OpsQuestionController.java), [MetricsController.java](../backend/src/main/java/com/hackerrank/challenge/controller/MetricsController.java), [MeController.java](../backend/src/main/java/com/hackerrank/challenge/controller/MeController.java) completos.
- Todos usan DTOs de entrada/salida; ninguna entidad JPA se expone.
- Única excepción menor: [MeController.java](../backend/src/main/java/com/hackerrank/challenge/controller/MeController.java#L37) llama directo a `appUserRepository.findById(...)` en vez de pasar por un service. Ver L-1.
- Códigos HTTP correctos y documentados en Swagger (`@ApiResponse` por cada caso, incluyendo errores) en todos los endpoints revisados.
- Ningún `GET` escribe en la base — confirmado por lectura de cada método anotado `@GetMapping` en los 8 controllers: todos delegan a métodos de service anotados `@Transactional(readOnly = true)` (ver §4.2) o a repositorios `findX`/consultas de agregación. No encontré ningún `save`/`delete`/mutación de entidad alcanzable desde un `GET`.
- URLs sin verbos: `/api/orders`, `/api/orders/{id}/status` (PATCH), `/api/questions/{id}/answers` (POST, sustantivo plural en vez de `/answer` + verbo), `/api/questions/{id}/status` (PATCH), `/api/auth/tokens` (POST, no `/login`). Cumple la convención del plan al pie de la letra.

### 4.2 Services — **Cumple, con 1 bug funcional (H-1)**

- Todos son clases concretas (`OrderService`, `QuestionService`, `AuthService`, `MetricsService`, `OpsHealthService`, etc.), sin sufijo `ServiceImpl`, sin interfaces artificiales.
- Interfaces reales solo donde se justifican: `QuestionPriorityStrategy` (variación real: 4 implementaciones) y `NotificationChannel` (variación real: 1 implementación hoy + extensibilidad probada por test con `FakeNotificationChannel`).
- Inyección 100% por constructor — verificado con `grep` de `@Autowired` en `src/main`: **0 resultados**.
- `@Transactional` presente y correctamente discriminado entre lectura (`readOnly = true`) y escritura en los 7 services que lo usan (`OrderService`, `QuestionService`, `MetricsService`, `OpsHealthService`, `NotificationService`, `QuestionReevaluationService`). `NotificationService#retryFailed` y `QuestionReevaluationService#reevaluateOne` usan `Propagation.REQUIRES_NEW` correctamente para que una falla en una notificación no arrastre el resto del lote — buen diseño de resiliencia.
- **H-1 (bug funcional)**: [QuestionService.java](../backend/src/main/java/com/hackerrank/challenge/service/QuestionService.java#L158-L166) — el parámetro `unresolvedOnly` de `listSellerQueue` nunca cambia el comportamiento: las dos ramas del operador ternario son idénticas.

### 4.3 Repositories — **Cumple**

- Sin lógica de negocio; solo acceso a datos (consultas Spring Data + `@Query` JPQL/nativo + agregaciones).
- Lock pesimista correcto: [OrderRepository.findByIdForUpdate](../backend/src/main/java/com/hackerrank/challenge/repository/OrderRepository.java#L25-L29) usa `@Lock(LockModeType.PESSIMISTIC_WRITE)`, consistente con lo documentado y probado por el test de concurrencia (`BuyerQuestionControllerTest#concurrentCreationsNeverExceedTheFiveOpenCap`, 10 hilos concurrentes, verificado passing).
- N+1 evitado explícitamente donde importa: `OrderService#listOrders` resuelve `hasOpenQuestions` para toda la página con **una sola query IN** ([QuestionRepository.findOrderIdsWithOpenQuestions](../backend/src/main/java/com/hackerrank/challenge/repository/QuestionRepository.java#L39-L46)) en vez de N queries — comentario explícito en el código confirma la intención.
- Aislamiento por vendedor: toda query de lectura seller-scoped recibe `sellerId` como parámetro y lo aplica primero en el `WHERE` (`findByIdAndSellerId`, `findPageBySeller`, `countBySeller`, `findBySellerIdAndStatusAndCreatedAtAfter`, etc.).
- Único native query: [QuestionRepository.avgResponseTimeSeconds](../backend/src/main/java/com/hackerrank/challenge/repository/QuestionRepository.java#L85-L92) usa `EXTRACT(EPOCH FROM ...)`, sintaxis PostgreSQL. Funciona porque H2 corre en `MODE=PostgreSQL` — confirmado indirectamente: `MetricsControllerTest` (que ejercita este método) está entre los 122 tests verdes. Igual lo marco como riesgo de portabilidad (L-2) porque no hay garantía de que H2 soporte cada función PG indefinidamente entre versiones.
- Índices: `orders(seller_id, created_at, status)` y `orders(seller_id, buyer_id)` presentes en [V2__domain_schema.sql](../backend/src/main/resources/db/migration/V2__domain_schema.sql#L41-L42), tal como exige el plan. También hay índices en `questions(seller_id, created_at)`, `questions(order_id, seller_id)`, `notifications(question_id, seller_id)`, `order_items(order_id, seller_id)`.

### 4.4 DTOs — **Cumple**

- Todos son `record` (verificado en los 17 archivos de `dto/`).
- Bean Validation presente en los DTOs de entrada públicos: [LoginRequest](../backend/src/main/java/com/hackerrank/challenge/dto/LoginRequest.java) (`@Pattern` anclado `^...$`, `@Size`), [CreateQuestionRequest](../backend/src/main/java/com/hackerrank/challenge/dto/CreateQuestionRequest.java) (`@NotBlank @Size(max=2000)`), [AnswerQuestionRequest](../backend/src/main/java/com/hackerrank/challenge/dto/AnswerQuestionRequest.java), [UpdateOrderStatusRequest](../backend/src/main/java/com/hackerrank/challenge/dto/UpdateOrderStatusRequest.java)/[UpdateQuestionStatusRequest](../backend/src/main/java/com/hackerrank/challenge/dto/UpdateQuestionStatusRequest.java) (`@NotNull`).
- Entidades JPA nunca expuestas — confirmado en todos los controllers/services: siempre se retorna un DTO.
- `OrderSummaryResponse`/`QuestionResponse` tienen responsabilidades claras y distintas; `QuestionResponse` omite deliberadamente email/teléfono del comprador (campo `buyerName` solamente) y documenta por qué en el Javadoc.
- `CreateQuestionRequest` valida longitud vía `@Size` pero **delega la validación de caracteres de control al service** ([QuestionTextValidator](../backend/src/main/java/com/hackerrank/challenge/service/QuestionTextValidator.java)) en lugar de un `@Pattern`, con una razón explícita documentada (un regex tendría que permitir `\n`/`\t` explícitamente). Decisión razonable, no es un incumplimiento.

### 4.5 Mappers — **Parcial** (ver M-1)

- [OrderMapper.java](../backend/src/main/java/com/hackerrank/challenge/mapper/OrderMapper.java) usa MapStruct correctamente: `unmappedTargetPolicy = ERROR`, mapeos explícitos para campos derivados (`totalArs`, `itemCount` vía `@Named`), sin lógica de negocio dentro.
- No existen mappers para `Question → QuestionResponse` ni para `Seller/agregaciones → SellerHealthResponse`/métricas: se construyen manualmente dentro del service (`QuestionService#toResponse`, `OpsHealthService#toRow`). Ver M-1.

### 4.6 Scoring y Notificaciones — **Cumple, ejemplar**

- `service/scoring`: Strategy pattern limpio — `QuestionPriorityStrategy` (interfaz) + 4 implementaciones (`WaitingTimePriorityStrategy`, `OrderValuePriorityStrategy`, `ComplaintKeywordPriorityStrategy`, `OrderStatusPriorityStrategy`), agregadas por `QuestionPriorityService` sin que el agregador conozca las reglas individuales. Coincide exactamente con la fórmula del plan (espera 1pt/h tope 40, valor 0/10/20, keywords 30 con límite de palabra `\b...\b` e insensibilidad a acentos vía NFD, estado SHIPPED/DELIVERED 10; niveles LOW/MEDIUM/HIGH/CRITICAL en los cortes documentados). Cubierto por [QuestionPriorityServiceTest.java](../backend/src/test/java/com/hackerrank/challenge/service/scoring/QuestionPriorityServiceTest.java).
- `service/notification`: evento `QuestionEscalatedEvent` + `@TransactionalEventListener(AFTER_COMMIT)` (nunca notifica una pregunta que se deshizo); idempotencia exacta por `(question, level, channel)`; reintentos acotados a `MAX_ATTEMPTS = 3`; extensibilidad probada con un canal falso registrado como bean de Spring sin tocar el dispatcher (`FakeNotificationChannel`, [NotificationServiceTest.java](../backend/src/test/java/com/hackerrank/challenge/service/notification/NotificationServiceTest.java)) — exactamente lo pedido en el plan ("Test de extensibilidad").
- Mensajes sin PII: verificado tanto por lectura del código (`NotificationChannel.NotificationMessage` solo lleva IDs + score + texto de la pregunta) como por un test explícito (`messageNeverContainsBuyerPii`).
- **M-2**: código muerto/duplicado menor en `NotificationService` — ver abajo.

### 4.7 Config — **Cumple**

- `SecurityConfig`: JWT HS256 vía `oauth2ResourceServer`, roles derivados del claim `role`, rutas públicas acotadas exactamente a lo documentado (`/`, `/index.html`, `/assets/**`, `/actuator/health`, `POST /api/auth/tokens`, `POST /api/buyer/**`, swagger apagable). 401/403 emitidos como `ProblemDetail` con headers CORS. `/actuator/metrics` restringido a `hasRole('OPS')`.
- `CorsConfig`/`SecurityConfig#corsConfigurationSource`: un único bean `CorsConfigurationSource`, aplicado también a los 401/403 de Security vía el `CorsFilter` de máxima precedencia — tal como exige el plan.
- `JwtKeyConfig`: genera clave aleatoria si falta `APP_JWT_SECRET`, con `log.warn` explícito; valida mínimo 32 bytes si se provee.
- `PayloadSizeLimitFilter`: 413 por `Content-Length` antes de cualquier parsing, acotado a `/api/buyer/**`.
- `CorrelationIdFilter`: máxima precedencia, regex de validación del id entrante, MDC correctamente limpiado en el `finally`.
- `CacheConfig`: Caffeine, un único cache (`revenueMetrics`), TTL 5 min — coincide con el plan.
- `DevDataSeeder`/`VolumeDataSeeder`: no escriben si ya hay datos (idempotentes), fechas relativas a `now()`, separación correcta entre dataset de demo (activo) y de volumen (apagado por `SEED_VOLUME_ENABLED`).

---

## 5. Hallazgos clasificados

### High

**H-1 — Parámetro `unresolvedOnly` ignorado en la cola del vendedor**
- **Severidad**: High
- **Archivo**: [QuestionService.java, líneas 157-167](../backend/src/main/java/com/hackerrank/challenge/service/QuestionService.java#L157-L167)
- **Regla incumplida**: BACKEND_GUIDELINES.md §"Fase de auditoría" (errores potenciales) / calidad funcional general; también contradice el propio Javadoc del controller (`GET /api/questions?unresolved=true`) que sugiere que `false` debería devolver también las resueltas.
- **Descripción**: `listSellerQueue(sellerId, unresolvedOnly, ...)` tiene un `if/else` donde **ambas ramas llaman exactamente al mismo método** (`findBySellerIdAndStatusAndCreatedAtAfter(sellerId, QuestionStatus.OPEN, ...)`), así que pasar `unresolved=false` no tiene ningún efecto: siempre se devuelven solo las `OPEN`.
- **Impacto**: si en el futuro el frontend (u otro consumidor de la API, p. ej. un cliente de QA/Swagger) intenta pedir `unresolved=false` para ver el historial completo de preguntas de la cola, recibirá silenciosamente el mismo resultado que `true` sin ningún error. Hoy no afecta al usuario final porque `frontend/src/features/questions/types/questions.dto.ts` y `questionsApi.ts` siempre mandan `unresolved: filters.unresolved ?? true` (nunca `false` en la UI actual) — confirmado por `grep` en `frontend/src/features/questions/**`. Es decir: **bug real, impacto funcional actualmente nulo pero latente**.
- **No verificado** *(en el momento de la auditoría original)*: si existía algún test que ejercite `unresolved=false` — no se encontró ninguno; el bug no estaba cubierto.
- **Solución aplicada**: diferenciar las dos ramas, agregando `QuestionRepository#findBySellerIdAndCreatedAtAfter(sellerId, from)` (sin filtro de estado) para `unresolvedOnly = false`.
- **✅ ESTADO: CORREGIDO Y VERIFICADO (TDD)**
  1. **Test escrito primero**: `QuestionControllerTest#unresolvedFalseIncludesResolvedQuestionsWithinTheSameWindowAndSellerScope` ([QuestionControllerTest.java](../backend/src/test/java/com/hackerrank/challenge/controller/QuestionControllerTest.java#L339-L378)) — compara el `total` de `unresolved=true` contra `unresolved=false` (debe ser estrictamente mayor, mismo tamaño de página, mismo vendedor va token), exige que `unresolved=false` incluya al menos una pregunta `RESOLVED`, y confirma que la cola del vendedor nunca expone `sellerName` (aislamiento/forma de respuesta sin cambios).
  2. **Confirmado en rojo**: corrida aislada (`gradle test --tests "...unresolvedFalseIncludesResolvedQuestionsWithinTheSameWindowAndSellerScope"`) contra el código original → `1 test completed, 1 failed`, `AssertionError` en el assert `allTotal > unresolvedOnlyTotal` (ambos devolvían el mismo total, confirmando el bug).
  3. **Fix aplicado**: nuevo método [QuestionRepository.findBySellerIdAndCreatedAtAfter](../backend/src/main/java/com/hackerrank/challenge/repository/QuestionRepository.java#L34-L38) (sin filtro de `status`, misma ventana de 30 días, mismo `sellerId`); [QuestionService.listSellerQueue](../backend/src/main/java/com/hackerrank/challenge/service/QuestionService.java#L157-L166) ahora usa ese método cuando `unresolvedOnly = false`, en vez de repetir la query filtrada por `OPEN`. El límite de página y el `urgentOnly` posterior no cambiaron.
  4. **Confirmado en verde**: `gradle test --tests "com.hackerrank.challenge.controller.QuestionControllerTest"` → `BUILD SUCCESSFUL`, todos los tests de la clase (incluido el nuevo) en verde.

### Medium

**M-1 — Mapeo manual de DTOs fuera de `OrderMapper` (sin MapStruct)**
- **Severidad**: Medium
- **Archivo**: [QuestionService.java, método `toResponse`, líneas 243-266](../backend/src/main/java/com/hackerrank/challenge/service/QuestionService.java#L243-L266); [OpsHealthService.java, método `toRow`, líneas 143-166](../backend/src/main/java/com/hackerrank/challenge/service/OpsHealthService.java#L143-L166)
- **Regla incumplida**: BACKEND_GUIDELINES.md §"Mappers" ("Utilizar MapStruct para el mapeo entre entidades y DTOs"). Ver también el conflicto reportado en §2: el plan no exige MapStruct universal, así que esto se marca Medium (calidad/consistencia) y no High.
- **Descripción**: `QuestionResponse` y `SellerHealthResponse` se construyen con `new XxxResponse(campo1, campo2, ...)` directamente en el service, mezclando datos de la entidad con datos calculados en runtime (score, nombre de otro agregado). `OrderMapper` es el único mapper MapStruct del proyecto.
- **Impacto**: inconsistencia de convención entre DTOs; un cambio de campo en `Question`/`Seller` no hace fallar la compilación como sí lo haría con `unmappedTargetPolicy = ERROR` — el riesgo de "olvidar" un campo nuevo es mayor en estos dos puntos que en `OrderMapper`.
- **Solución recomendada**: evaluar si conviene un mapper parcial (MapStruct para los campos 1:1 de la entidad, con el resto decorado manualmente en el service) o documentar explícitamente en AGENTS.md que estos dos DTOs son casos legítimos de mapeo manual por combinar múltiples fuentes.
- **✅ ESTADO: DOCUMENTADO, SIN MIGRAR (decisión del usuario)** — se agregó un párrafo en [AGENTS.md](../AGENTS.md), sección "Convenciones de capas y errores", explicando que `OrderMapper` cubre `Order`/`OrderItem` (mapeo casi 1:1) mientras que `QuestionResponse`/`SellerHealthResponse` se arman a mano a propósito porque combinan datos que no vienen de una sola entidad (score/nivel calculados en runtime por `QuestionPriorityService`, agregaciones por seller). No se tocó código de producción ni se agregó ningún mapper nuevo.

**M-2 — Código muerto/duplicado en `NotificationService`**
- **Severidad**: Medium
- **Archivo**: [NotificationService.java, líneas 76-85](../backend/src/main/java/com/hackerrank/challenge/service/notification/NotificationService.java#L76-L85)
- **Regla incumplida**: BACKEND_GUIDELINES.md §"Fase de auditoría" (código duplicado, mantenibilidad).
- **Descripción**: el método privado `notifyIfOpen` duplica exactamente la lógica de `evaluateAndNotify` (carga la pregunta/orden, calcula el score, llama `escalateIfWarranted`), salvo que recibe la entidad en vez del id. Ambos coexisten; `evaluateAndNotify` es invocado por el listener del evento, `notifyIfOpen` solo por `retryFailed`.
- **Impacto**: mantenibilidad — un cambio en la lógica de evaluación debía replicarse en dos lugares; riesgo de que divergieran con el tiempo.
- **Solución aplicada**: unificado en un solo método privado (`notifyIfOpen(Question)`), y `evaluateAndNotify(UUID)` ahora solo carga la entidad por id y delega (`questionRepository.findById(questionId).ifPresent(this::notifyIfOpen)`).
- **✅ ESTADO: CORREGIDO Y VERIFICADO, SIN CAMBIO DE COMPORTAMIENTO** — ver [NotificationService.java, líneas 60-83](../backend/src/main/java/com/hackerrank/challenge/service/notification/NotificationService.java#L60-L83). `retryFailed()` sigue llamando a `notifyIfOpen(Question)` directamente (ya tiene la entidad cargada, no necesita el camino por id); `evaluateAndNotify(UUID)` sigue siendo el único punto de entrada público usado por el listener del evento. La suite `NotificationServiceTest` (6 tests: idempotencia, PII, reintentos, tope de 3 intentos, no-notificación en LOW/MEDIUM) corrió completa en verde después del cambio (`gradle test --tests "...NotificationServiceTest"` → `BUILD SUCCESSFUL`).

**M-3 — `NotificationDeliveryException` nunca se lanza en producción**
- **Severidad**: Medium
- **Archivo**: [EmailLogNotificationChannel.java](../backend/src/main/java/com/hackerrank/challenge/service/notification/EmailLogNotificationChannel.java), [NotificationDeliveryException.java](../backend/src/main/java/com/hackerrank/challenge/service/notification/NotificationDeliveryException.java)
- **Regla incumplida**: BACKEND_GUIDELINES.md §"Arquitectura adicional" (idempotencia, manejo de errores) — more bien una observación de cobertura real vs. documentada.
- **Descripción**: la interfaz `NotificationChannel#send` documenta que debe lanzar `NotificationDeliveryException` ante un fallo, pero la única implementación real (`EmailLogNotificationChannel`) **nunca falla** (solo loguea). El camino de reintento/fallo (`NotificationService#notifyChannel` captura `RuntimeException`) solo se ejerce hoy a través del canal de test (`FakeNotificationChannel`).
- **Impacto**: bajo (es el comportamiento esperado de un canal de log que no tiene por qué fallar), pero significa que el flujo de reintentos **nunca se activa en un entorno real** con el único canal productivo existente — es importante que quede explícito que esta rama de código es "teórica" hasta que se agregue un canal real (Slack/SMS) que sí pueda fallar.
- **Solución recomendada**: ninguna acción de código necesaria; sugiero una nota en AGENTS.md aclarando que el camino de reintento solo se ejercita hoy vía test, para que quien agregue el próximo canal real sepa que ese código no tiene cobertura de producción todavía.

**M-4 — `backend/bin/` parcialmente versionado en git**
- **Severidad**: Medium
- **Archivo**: `.gitignore` (raíz, **read-only en este entorno, no se modificó**); archivo trackeado en el índice de git: `backend/bin/main/application.properties`
- **Regla incumplida**: Checklist de cierre de hito de AGENTS.md ("Sin dependencias declaradas sin usar ni archivos compilados versionados"); BACKEND_GUIDELINES.md §6 ("no haya... compilados commiteados").
- **Descripción**: `git ls-files` mostraba `backend/bin/main/application.properties` como trackeado. `backend/bin/` es el directorio de salida de compilación usado por algunos IDEs (Eclipse/VS Code Java extension) para `backend/src/main/resources` — no es `.class` compilado, pero es un artefacto de build que no debería versionarse. El `.gitignore` actual excluye `build/` y `*.class` pero **no excluye `bin/`**.
- **Impacto**: bajo en este caso puntual (1 archivo, no ejecutable), pero el directorio `backend/bin/` existía completo en el filesystem (`bin/main/`, `bin/default/`, `bin/generated-sources/`, `bin/generated-test-sources/`, `bin/test/`) y sin la regla en `.gitignore` cualquier archivo nuevo que caiga ahí se trackearía por accidente.
- **Nota**: `.gitignore` es un archivo de solo lectura en este entorno — no se modificó.
- **✅ ESTADO: BORRADO DEL DISCO (segunda ronda de remediación)** — se ejecutó `rm -rf backend/bin` directamente sobre el filesystem, **sin usar ningún comando de git** (no `git rm`) y sin tocar `.gitignore`. Esto elimina el directorio completo del working tree, incluyendo `bin/main/application.properties`. Pendiente, fuera del alcance de esta tarea porque requeriría comandos de git: destrackear `backend/bin/main/application.properties` del índice (`git rm --cached`) y agregar `bin/` a `.gitignore` para que Gradle/el IDE no lo vuelva a trackear si se regenera. Hasta que eso se haga, `git status` mostrará ese archivo como eliminado (`deleted:`) en el working tree.

### Low

**L-1 — `MeController` accede a un repository directamente**
- **Severidad**: Low
- **Archivo**: [MeController.java, líneas 27-39](../backend/src/main/java/com/hackerrank/challenge/controller/MeController.java#L27-L39)
- **Regla incumplida**: BACKEND_GUIDELINES.md §"Controllers" ("No deben acceder directamente a repositories").
- **Descripción**: `MeController` inyecta `AppUserRepository` y lo consulta directamente (`appUserRepository.findById(...)`), sin pasar por un service.
- **Impacto**: mínimo — es un endpoint muy simple (lectura por id, sin lógica de negocio real más allá de un 401 si no existe), pero rompe la convención estricta de capas de forma literal.
- **Solución aplicada**: extraído `UserService#findAuthenticatedUser(UUID)`.
- **✅ ESTADO: CORREGIDO** — nuevo [UserService.java](../backend/src/main/java/com/hackerrank/challenge/service/UserService.java) (clase concreta, `@Transactional(readOnly = true)`, constructor injection, mismo mensaje/código 401 que antes). [MeController.java](../backend/src/main/java/com/hackerrank/challenge/controller/MeController.java) ya no inyecta `AppUserRepository`; inyecta `UserService` y delega. Sin cambio de contrato de API (mismo DTO de salida, mismo 401 ante usuario inexistente). No había un `MeControllerTest` dedicado; el endpoint sigue cubierto indirectamente por los flujos de login de `AuthControllerTest`/`QuestionControllerTest`, que no cambiaron.

**L-2 — Dependencia de sintaxis PostgreSQL en un native query sobre H2**
- **Severidad**: Low
- **Archivo**: [QuestionRepository.java, líneas 85-92](../backend/src/main/java/com/hackerrank/challenge/repository/QuestionRepository.java#L85-L92)
- **Regla incumplida**: ninguna regla explícita violada; se marca como riesgo de mantenibilidad/portabilidad.
- **Descripción**: `avgResponseTimeSeconds` usa `EXTRACT(EPOCH FROM (answered_at - created_at))`, que funciona hoy porque H2 corre en modo de compatibilidad PostgreSQL (`MODE=PostgreSQL`), confirmado porque `MetricsControllerTest` (que ejercita esta query) está entre los 122 tests en verde.
- **Impacto**: bajo mientras el proyecto siga en H2; si en algún momento se migra a un Postgres real debería seguir funcionando (`EXTRACT(EPOCH FROM ...)` es sintaxis nativa de Postgres), pero es sintaxis nativa no portable si cambiara el motor.
- **Solución recomendada**: ninguna acción necesaria mientras el stack siga siendo H2/PostgreSQL-mode; documentar la dependencia si se evalúa cambiar de motor en el futuro.

**L-3 — Javadoc de `NotificationService#escalateIfWarranted` no aclara el no-op para niveles bajos**
- **Severidad**: Low
- **Archivo**: [NotificationService.java, líneas 97-103](../backend/src/main/java/com/hackerrank/challenge/service/notification/NotificationService.java#L97-L103)
- **Descripción**: menor, cosmético — el comportamiento es correcto y está testeado (`doesNotNotifyForLowOrMediumLevels`), solo la documentación podría ser un poco más explícita sobre el temprano `return` para LOW/MEDIUM.
- **Impacto**: ninguno funcional.
- **Solución recomendada**: opcional, mejora cosmética de comentario.

**L-4 — `AppUser`/`Buyer` sin `equals`/`hashCode` explícitos (entidades JPA)**
- **Severidad**: Low
- **Archivo**: todas las entidades en `domain/` (ej. [Buyer.java](../backend/src/main/java/com/hackerrank/challenge/domain/Buyer.java), [Order.java](../backend/src/main/java/com/hackerrank/challenge/domain/Order.java))
- **Regla incumplida**: BACKEND_GUIDELINES.md §"Lombok" ("Revisar si existen problemas con equals, hashCode o toString en entidades JPA").
- **Descripción**: ninguna entidad define `equals`/`hashCode` (ni por Lombok ni a mano); Java usa identidad de objeto por defecto. No until se usa `@Data`/`@EqualsAndHashCode`, así que no hay riesgo del problema clásico de Lombok (`equals` basado en campos mutables o relaciones lazy que disparan N+1). Las colecciones (`Order.items`, tipo `List`) no dependen de `equals`/`hashCode` de sus elementos para su semántica actual.
- **Impacto**: ninguno detectado en el código actual (no until se usan estas entidades como claves de `Set`/`Map` en el código de producción; `OpsHealthService`/`QuestionService` usan `Map<UUID, Order>` con el id como clave, no la entidad).
- **Solución recomendada**: ninguna acción necesaria; mencionar como buena práctica si en el futuro se agregan colecciones `Set<Entity>`.

---

## 6. Verificaciones adicionales solicitadas

| Verificación | Resultado | Evidencia |
|---|---|---|
| Tests cubren reglas de negocio, errores y límites (no solo camino feliz) | **Cumple** | Tests de 409 (transición inválida, pregunta ya resuelta, duplicado), 404 (cross-seller, ventana 30 días), 429 (rate limit login, rate limit buyer, cupo de 5 abiertas), 413 (payload), 403 (Ops vs Seller), test de concurrencia real con 10 hilos. No ejecuté "romper una regla a propósito" yo mismo (restricción de "no modificar código"), pero los tests ya existentes demuestran ese patrón (p.ej. `questionOlderThan30DaysReturns404` fuerza la condición límite vía reflexión). |
| Ningún `GET` modifica la base de datos | **Cumple** | Revisé los 8 controllers; todo `@GetMapping` llama a un método de service `readOnly=true` o a una consulta de agregación. |
| URLs sin verbos | **Cumple** | Confirmado endpoint por endpoint en §4.1. |
| Códigos HTTP correctos | **Cumple** | 200/201/400/401/403/404/409/413/429 usados consistentemente y documentados en Swagger. |
| Sin dependencias sin usar | **Cumple** | `build.gradle` tiene exactamente las dependencias de la lista cerrada de AGENTS.md, todas usadas (Security, OAuth2 resource server, Validation, Lombok, MapStruct, Cache+Caffeine, Flyway, H2, Actuator, springdoc). `junit-platform-launcher` (marcado "⏳ pendiente" en AGENTS.md) correctamente **no** está agregado todavía. |
| Sin archivos compilados commiteados | **Parcial** | Ver M-4: `backend/bin/` fue **borrado del disco** en la segunda ronda de remediación (sin comandos de git); `backend/bin/main/application.properties` sigue trackeado en el índice de git hasta que se corra `git rm --cached` (no solicitado). `backend/build/` no está trackeado (`git ls-files` = 0 resultados). |
| Entradas validadas (regex anclado, longitudes, tipos) | **Cumple** | `LoginRequest` usa `@Pattern(regexp = "^...$")` anclado; `@Size`/`@NotBlank`/`@NotNull` presentes en todos los DTOs de entrada. |
| Tests fallan si se rompe una regla de negocio | **No verificado** | No rompí código a propósito (restricción explícita de esta auditoría: "no modifiques código"). La inspección de los tests existentes sugiere que sí fallarían (aserciones específicas de estado/status/cuerpo), pero no lo demostré ejecutándolo. |
| Aislamiento entre vendedores en tests | **Cumple** | `SellerIsolationTest` (4 tests contra el esquema real de Flyway, no el generado por Hibernate) + aislamiento cruzado verificado también en `OrderControllerTest`/`QuestionControllerTest` (404 al acceder a recurso de otro seller). |
