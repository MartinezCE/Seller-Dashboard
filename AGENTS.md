# Reglas para Agentes

> Esta guía describe solo lo que ya existe en el proyecto y se amplía hito a hito. Estado actual: **Bloque 2.6** (CSP restrictiva + revisión de convenciones + cierre de documentación), último hito del Bloque 2. Incluye también **Bloque 2.5** (vista Ops — cola global de preguntas + salud por vendedor), **Bloque 2.4** (métricas: cards + gráfico Recharts) y **Bloque 2.3** (preguntas: detalle de orden + cola de pendientes del vendedor). Backend completo hasta el **Hito 8** (observabilidad: correlación X-Correlation-Id + logs estructurados; seed de volumen 200k para performance).

## Qué es el proyecto

Seller Dashboard: una app full stack donde los vendedores ven sus órdenes y responden preguntas de compradores, con métricas básicas de su tienda. Backend Java/Gradle/Spring Boot + frontend React/TypeScript/Vite, corriendo en el entorno de HackerRank.

Leer antes de tocar código: [docs/challenge-meli-seller-dashboard-es.md](docs/challenge-meli-seller-dashboard-es.md) (enunciado completo) y [PROJECT_FILES_INSTRUCTIONS.md](PROJECT_FILES_INSTRUCTIONS.md) (restricciones del entorno).

## Estructura de carpetas actual

```
backend/
  build.gradle                                # dependencias backend (sin versiones manuales salvo indicación)
  .env / .env.example                         # plantilla de config local (sin secretos reales)
  src/main/java/com/hackerrank/challenge/
    Application.java                          # entrypoint Spring Boot
    config/CorsConfig.java                    # CorsFilter de máxima precedencia (source definido en SecurityConfig)
    config/SecurityConfig.java                # reglas de autorización, CORS explícito, 401/403 como ProblemDetail
    config/JwtKeyConfig.java                  # clave HS256 (APP_JWT_SECRET o aleatoria al arrancar)
    config/OpenApiConfig.java                 # esquema bearerAuth + server relativo "/" (ver nota abajo)
    config/DevDataSeeder.java                 # seed demo: 3 sellers + usuarios login (activo por defecto)
    config/VolumeDataSeeder.java              # seed de volumen (200k órdenes, Hito 8), apagado por defecto
    config/CorrelationIdFilter.java           # X-Correlation-Id en request/response + MDC (Hito 8)
    controller/AuthController.java            # POST /api/auth/tokens (login)
    controller/MeController.java              # GET /api/me (protegido, delega en UserService)
    controller/OrderController.java           # órdenes del vendedor (listado, detalle, cambio de estado)
    controller/QuestionController.java        # preguntas del vendedor (cola, responder, resolver)
    controller/BuyerQuestionController.java   # POST /api/buyer/** público (crear pregunta)
    controller/OpsQuestionController.java     # /api/ops/** (rol OPS): cola global + salud por vendedor
    controller/GlobalExceptionHandler.java    # errores como ProblemDetail (@RestControllerAdvice)
    config/PayloadSizeLimitFilter.java        # 413 si /api/buyer/** supera 16 KB
    service/AuthService.java                  # login: rate limit + credenciales + emisión de token
    service/TokenService.java                 # emisión de JWT HS256 (1h)
    service/LoginRateLimiter.java             # 5 fallos / 15 min por email+IP (en memoria)
    service/QuestionService.java              # ciclo de preguntas, lock pesimista en creación, colas
    service/QuestionTextValidator.java        # validación de texto de comprador (no destructiva)
    service/BuyerQuestionRateLimiter.java     # 10 intentos / min por IP en /api/buyer/** (en memoria)
    service/UserService.java                  # resuelve el usuario autenticado (JWT sub → AppUser) para MeController
    service/scoring/                          # Strategy de prioridad: una clase por criterio + agregador
    service/notification/                     # canales de notificación, evento post-commit, dispatcher, job
    service/OpsHealthService.java             # salud por vendedor (rol OPS), siempre en vivo
    domain/                                   # entidades JPA: Seller, Buyer, Product, Order, OrderItem, Question,
                                              #   Notification, AppUser (+ enums de estado y AppUserRole)
    repository/                               # Spring Data JPA, uno por entidad (incluye AppUserRepository)
    repository/ops/                           # proyecciones de agregación (salud Ops), sin exponer entidades
    dto/                                      # records de entrada/salida (incluye DTOs de preguntas y score)
  src/main/resources/
    logback-spring.xml                        # logs estructurados (key=value) con correlationId (Hito 8)
    application.properties                    # puerto 8080, H2 en memoria, Flyway, CORS, actuator, jwt, swagger
    db/migration/V1__init.sql                 # migración inicial
    db/migration/V2__domain_schema.sql        # esquema de dominio con claves compuestas por seller_id
    db/migration/V3__app_users.sql            # tabla de usuarios de login (rol + seller_id con CHECK)
  src/test/java/com/hackerrank/challenge/
    ApplicationTest.java                      # test de contexto
    config/DevDataSeederTest.java             # verifica el dataset seed
    config/VolumeDataSeederTest.java          # seed de volumen apagado por defecto (Hito 8)
    config/CorrelationIdFilterTest.java       # X-Correlation-Id en 200/401, id inválido → regenerado (Hito 8)
    config/SecurityConfigTest.java            # rutas públicas vs protegidas, CORS en 401, preflight
    controller/AuthControllerTest.java        # login válido/inválido, rate limit, expiración, acceso con token
    repository/SellerIsolationTest.java       # la base rechaza mezclar datos de dos vendedores
frontend/
  package.json                                # scripts npm (install/start/test) y dependencias frontend; "type": "module"
                                              #   (necesario: @tailwindcss/vite es ESM-only; sin esto Vite intenta
                                              #   cargar vite.config.ts como CJS y falla al resolverlo).
  vite.config.ts                              # host 0.0.0.0, port 3000, strictPort, allowedHosts, plugins Tailwind
                                              #   + CSP, config de Vitest (jsdom + setupFiles). vite.config.mts/.mjs/
                                              #   .d.mts son artefactos compilados por tsconfig.node.json (Node
                                              #   resuelve .mjs/.mts con prioridad sobre .ts): se regeneran con
                                              #   `npx tsc -b tsconfig.node.json --force` tras tocar vite.config.ts
                                              #   o vite-plugin-csp.ts, nunca a mano.
  vite-plugin-csp.ts                          # Bloque 2.6: genera la CSP (meta tag) inyectada en index.html,
                                              #   igual en dev y build (ver sección "Frontend: CSP" abajo).
  src/
    main.tsx, App.tsx                         # App monta BrowserRouter + QueryProvider + AuthProvider + AppRouter
    config/api.ts                             # baseURL derivado de window.location.host
    App.test.tsx                              # tests Vitest de alto nivel (redirect a login, pantalla autenticada)
    app/                                       # router, providers, layout y rutas protegidas
      AppRouter.tsx                            # todas las rutas: /login pública, resto bajo ProtectedRoute
      AppLayout.tsx                            # menú lateral + barra superior (agrupado por rol, responsive)
      QueryProvider.tsx                        # QueryClient único de la app (Bloque 2.2)
      ProtectedRoute.tsx                       # exige sesión y, opcionalmente, rol; redirige a /login o /
      HomeRedirect.tsx                         # "/" → home del rol (postLoginPathForRole)
      PlaceholderPage.tsx                      # placeholder temporal para pantallas aún no construidas
      navConfig.ts                             # grupos de menú por rol (Resumen/Gestión vs Operaciones)
    features/
      auth/                                    # login, sesión y guardas de rol (Bloque 2.1)
        api/authApi.ts                         # POST /api/auth/tokens, GET /api/me
        types/auth.dto.ts                     # LoginCredentials, TokenResponse (contratos de la API)
        types/auth.types.ts                   # Role, CurrentUser (dominio reutilizado)
        hooks/AuthContext.tsx, useAuth.ts       # estado de sesión en memoria + sincronizado con sessionStorage
        pages/LoginPage.tsx (+ .test.tsx)       # tarjeta de login, errores accesibles (401/429/400)
        postLoginPath.ts                        # a dónde va cada rol tras loguearse
        index.ts                                # barrel: único punto de import para otras features/app
      orders/                                  # listado, filtros, detalle y cambio de estado (Bloque 2.2)
        api/ordersApi.ts                        # GET /api/orders, GET /api/orders/{id}, PATCH .../status
        types/orders.dto.ts                     # OrderSummary, OrderItem, OrderDetail, OrderPage, OrderListFilters
        types/orders.types.ts                   # OrderStatus (dominio reutilizado por el DTO y por orderStatusLabels.ts)
        hooks/useOrders.ts, useOrder.ts          # TanStack Query: lista (keepPreviousData) y detalle
        hooks/useUpdateOrderStatus.ts            # mutación de cambio de estado; invalida listas, setea detalle
        hooks/useOrderFilters.ts                 # filtros + cursor sincronizados con la URL (querystring)
        components/OrderFiltersBar.tsx           # filtros: estado, comprador/orden, rango de fechas (resaltados en azul si tienen valor)
        components/OrderTable.tsx                # tabla de listado (scroll horizontal propio)
        components/OrderItemsTable.tsx           # ítems del detalle de orden
        components/OrderStatusActions.tsx         # botones de próximos estados; confirma CANCELLED/RETURNED
        components/orderStatusLabels.ts          # labels/tonos/transiciones válidas (espejo de Order#transitionTo)
        pages/OrderListPage.tsx (+ .test.tsx)    # listado: carga/error/vacío, filtros, paginado adelante/atrás
        pages/OrderDetailPage.tsx (+ .test.tsx)  # detalle: ítems, acción de cambio de estado, preguntas de la orden
        index.ts                                 # barrel: único punto de import para otras features/app
      questions/                                # preguntas de la orden + cola de pendientes del vendedor (Bloque 2.3)
        api/questionsApi.ts                      # GET /api/orders/{id}/questions, GET /api/questions, POST .../answers, PATCH .../status
        types/questions.dto.ts                   # Question, ScoreBreakdown, QuestionPage, QuestionQueueFilters
        types/questions.types.ts                 # QuestionStatus, PriorityLevel (dominio reutilizado por el DTO y por questionLabels.ts)
        hooks/useOrderQuestions.ts, useQuestionQueue.ts  # TanStack Query: preguntas de una orden y cola paginada (unresolved)
        hooks/useAnswerQuestion.ts, useResolveQuestion.ts # mutaciones: responder (auto-resuelve) y resolver sin responder
        components/QuestionCard.tsx               # pregunta + desglose de score + form de respuesta/resolución (texto como texto plano, nunca dangerouslySetInnerHTML)
        components/ScoreBreakdownDetail.tsx        # desglose de los 4 criterios de scoring
        components/OrderQuestionList.tsx           # lista de preguntas de una orden (usada en OrderDetailPage)
        components/questionLabels.ts                # labels/tonos de PriorityLevel y QuestionStatus
        pages/PendingQuestionsPage.tsx (+ .test.tsx) # cola de pendientes del vendedor (ordenada por score), enlaza a /orders/:id
        index.ts                                   # barrel: expone OrderQuestionList, PendingQuestionsPage y tipos
      metrics/                                  # facturación + preguntas, cards y gráfico (Bloque 2.4)
        api/metricsApi.ts                        # GET /api/metrics/revenue (cacheado 5 min backend), GET /api/metrics/questions (en vivo)
        types/metrics.dto.ts                     # RevenueMetrics, WeeklyRevenuePoint, QuestionMetrics (sin .types.ts: no hay un enum/dominio propio aparte del DTO)
        hooks/useRevenueMetrics.ts, useQuestionMetrics.ts # TanStack Query; useRevenueMetrics usa staleTime=5min para espejar el cache del backend
        components/MetricCard.tsx                  # card genérica label/valor/hint
        components/RevenueChart.tsx                # gráfico de línea Recharts, serie de 6 semanas, eje Y desde 0
        pages/MetricsPage.tsx                      # home del vendedor tras login: cards + gráfico de facturación + cards de preguntas
        index.ts                                   # barrel: expone MetricsPage y tipos
      ops/                                       # cola global de preguntas + salud por vendedor, rol OPS (Bloque 2.5)
        api/opsApi.ts                              # GET /api/ops/questions, GET /api/ops/sellers/health
        types/ops.dto.ts                            # SellerHealth, OpsQueueFilters (QuestionPage se reusa de features/questions vía su index.ts, no se duplica)
        hooks/useOpsQuestionQueue.ts, useSellersHealth.ts # TanStack Query: cola paginada (sin staleTime, siempre en vivo) y salud por seller
        pages/OpsQuestionsPage.tsx (+ .test.tsx)   # cola global (todos los vendedores), sin link a /orders/:id (ruta seller-only)
        pages/SellersHealthPage.tsx (+ .test.tsx)  # una fila por seller: órdenes/revenue 30d, preguntas abiertas/urgentes, antigüedad, notificaciones fallidas
        index.ts                                   # barrel: expone OpsQuestionsPage, SellersHealthPage y tipos
    shared/                                     # cliente HTTP, componentes genéricos, formato, estilos
      api/httpClient.ts                         # axios + token de sessionStorage + logout automático en 401
      types/status.types.ts                     # Tone: compartido entre StatusBadge, Change y los labels de orders/questions (sin dueño claro)
      components/{Button,FormField,icons}.tsx   # UI genérica Tailwind (sin librería de componentes/íconos)
      components/StatusBadge.tsx                # etiqueta de color + texto (estado de orden, prioridad, etc.)
      components/ConfirmDialog.tsx              # modal de confirmación bloqueante (Escape/backdrop cierran)
      components/QueryStateView.tsx             # LoadingView/ErrorView(+Reintentar)/EmptyView reutilizables
      format.ts                                 # formatArs / formatDateTime (ARS, America/Argentina/Buenos_Aires)
      styles/index.css                          # único entrypoint `@import "tailwindcss"`
    test/
      setup.ts                                  # jest-dom matchers para Vitest
      renderWithProviders.tsx                   # render con MemoryRouter + QueryClientProvider + AuthProvider
plan.md / plan-infraestructura-base.md        # plan general (hitos, mejoras, §9.6 bugs) / plan inicial de infraestructura
docs/adr/0001-jwt-en-sessionstorage.md        # ADR: token en sessionStorage vs cookies
docs/adr/0002-csp-sin-style-src.md            # ADR: CSP sin default-src/style-src (Bloque 2.6)
setup.sh                                      # verifica java/gradle/node
```

## Cómo correr el proyecto

Todo se hace desde `frontend/`:

- `npm install` — instala dependencias del frontend y compila el backend.
- `npm start` — levanta backend (Gradle bootRun, puerto 8080) y frontend (Vite, puerto 3000) juntos.
- `npm test` — corre Vitest (frontend) y JUnit (backend).

## Restricciones del entorno (PROJECT_FILES_INSTRUCTIONS.md)

- Backend en puerto **8080**, frontend en puerto **3000**.
- El dev server del frontend debe correr en host **0.0.0.0** y con validación de host deshabilitada.
- La URL del backend se deriva en runtime reemplazando `3000` por `8080` en `window.location.host` (no usar `localhost:8080` hardcodeado).
- Comandos: `npm install` (desde `frontend/`), `npm start` (levanta backend y frontend juntos), `npm test`.

## Reglas de trabajo

- No escribir código ni tomar decisiones de diseño sin el OK explícito del usuario.
- No agregar dependencias sin aprobación previa.
- Si algo es ambiguo, preguntar; no asumir.
- Cada cambio termina con la app arrancando y los tests en verde.
- Código y comentarios en inglés; UI y documentación en español.
- No ejecutar comandos de git que modifiquen archivos.

## Checklist de cierre de hito

Todo hito (backend o frontend) se cierra solo si cumple este checklist:

- Los tests cubren errores y casos límite, no solo el camino feliz; se rompe a propósito una regla de negocio, se muestra el test fallando, y se restaura.
- Ningún endpoint `GET` modifica la base de datos.
- URLs sin verbos y códigos HTTP correctos (400/401/403/404/409/413/429 según corresponda).
- Sin dependencias declaradas sin usar ni archivos compilados versionados.
- `Dockerfile`, `README.md` y Swagger (desde que exista, Hito 2 en adelante) al día.

## Seguridad del enunciado

- Cada vendedor ve solo sus propias órdenes; nunca datos de otro vendedor.
- El texto ingresado por compradores (preguntas) es entrada no confiable y debe tratarse como tal.

## Seguridad y datos sensibles

Todo dato sensible nuevo (credenciales, JWT secret, API keys) va en `backend/.env` y se documenta en `backend/.env.example` en el mismo cambio. Nunca en el frontend ni hardcodeado.

- `backend/.env` está gitignored y no se commitea
- `backend/.env.example` se commitea con las claves documentadas (sin valores reales)
- Usar `${VARIABLE:default}` en `application.properties` para defaults de desarrollo
- `backend/.env` se carga vía `spring.config.import=optional:file:.env[.properties]` en `application.properties` (sin dependencia externa)

## Stack aprobado

**Lista cerrada: no se agregan dependencias fuera de esta lista sin aprobación explícita del usuario. No se sube la versión de Spring Boot (3.2.5) ni de Java (17).**

La instalación es gradual, hito a hito, según [plan.md](plan.md). Marcas: ✅ instalado · ⏳ aprobado, pendiente.

### Backend (`backend/build.gradle`)

| Dependencia | Estado | Hito |
|---|---|---|
| Java 17 | ✅ | base |
| Spring Boot 3.2.5 + Gradle (`io.spring.dependency-management`) | ✅ | base |
| `spring-boot-starter-web` | ✅ | base |
| `spring-boot-starter-data-jpa` | ✅ | base |
| `flyway-core` | ✅ | base |
| H2 (runtime, modo PostgreSQL vía URL JDBC) | ✅ | base |
| `spring-boot-starter-test` | ✅ | base |
| `spring-boot-starter-actuator` | ✅ | 0 |
| `spring-boot-starter-validation` | ✅ | 1 |
| Lombok (`@Getter`, constructores; prohibido `@Data`) | ✅ | 1 |
| MapStruct 1.5.5.Final + `lombok-mapstruct-binding` 0.2.0 | ✅ | 1 |
| `spring-boot-starter-security` | ✅ | 2 |
| `spring-boot-starter-oauth2-resource-server` | ✅ | 2 |
| springdoc-openapi `springdoc-openapi-starter-webmvc-ui:2.5.0` (línea 2.x para Spring Boot 3.x; la 1.x es para Boot 2) | ✅ | 2 (adelantado) |
| `spring-boot-starter-cache` + `com.github.ben-manes.caffeine:caffeine` (declarar **ambas**, sin versión manual, las gestiona el BOM; el starter solo no alcanza) | ✅ | 6 |
| `junit-platform-launcher` (declarar explícito para evitar warning de Gradle con JUnit 5) | ⏳ | cuando haga falta |

Notas backend:
- Esquema gestionado por Flyway con `ddl-auto=validate`; **nunca** usar `ddl-auto=update`.
- H2 **en memoria** (`jdbc:h2:mem:challenge;MODE=PostgreSQL`) desde el Hito 1; al ser volátil, el `DevDataSeeder` la repuebla en cada arranque.

## Modelo de datos (Hito 1)

- Tablas de dominio: `sellers`, `buyers`, `products`, `orders`, `order_items`, `questions`, `notifications` (la entidad de `notifications` llega en el Hito 5).
- **Convención multi-tenant**: toda tabla de negocio lleva `seller_id`. La PK es el `id` solo y `(id, seller_id)` es `UNIQUE`; las **FKs entre tablas de negocio son compuestas e incluyen `seller_id`**, referenciando ese `UNIQUE`. La base rechaza referencias cruzadas entre vendedores — verificado por `SellerIsolationTest`.
- En JPA: `@Id` simple (`UUID`); `seller_id` es columna plana obligatoria; las asociaciones usan `@JoinColumns` con `insertable/updatable = false` sobre las columnas de la FK compuesta.
- `questions.order_item_id` (opcional) referencia un **ítem de la orden**: `order_items` tiene `UNIQUE (id, order_id)` y `questions` FK `(order_item_id, order_id)` → la base rechaza un ítem de otra orden (test `questionCannotReferenceOrderItemFromAnotherOrder`).
- IDs `UUID`; `orders.version` (locking optimista); `currency` fija `ARS`; fechas `TIMESTAMP WITH TIME ZONE`.
- Índices: `orders(seller_id, created_at, status)` y `orders(seller_id, buyer_id)`.
- Seed: `DevDataSeeder` (3 sellers × 6 buyers con nombre **y email** reales, 6 productos, 12 órdenes variadas, fechas relativas a hoy); `VolumeDataSeeder` apagado por defecto (`SEED_VOLUME_ENABLED`), también con email por comprador.

## Órdenes (Hito 3)

- Endpoints `/api/orders` (JWT): `GET /api/orders` (paginado por cursor, 20/página por defecto, máx 100; ventana default 30 días; filtros `status`/`buyer`/`from`/`to`), `GET /api/orders/{id}` (detalle), `PATCH /api/orders/{id}/status` (cambio de estado).
  - `buyer`: texto libre, busca por substring case-insensitive en el nombre **o** email del comprador, **o** como prefijo del id de la orden (el código corto que se ve en la tabla: primeros 8 caracteres del UUID) (`OrderRepository#findPageBySeller`, `JOIN o.buyer b ... LOWER(b.fullName) LIKE ... OR LOWER(b.email) LIKE ... OR LOWER(str(o.id)) LIKE ...`), siempre `AND o.sellerId = :sellerId` primero. `OrderService#escapeLikePattern` escapa `%`, `_` y `\` del input del usuario antes de interpolarlo en el patrón `LIKE`, para que nunca se trate como wildcard.
- Máquina de estados (en el service, no en el DTO): `CREATED → PAID → PREPARING → SHIPPED → DELIVERED`; `CANCELLED` solo antes de `SHIPPED`; `RETURNED` solo después de `DELIVERED`. Transición inválida o conflicto de versión → `409`. Cursor de paginación mal formado → `400`.
- Toda consulta filtra por `sellerId` del token; orden de otro vendedor → `404`.
- Montos ARS; fechas zona `America/Argentina/Buenos_Aires`.
- DTOs records + MapStruct (`unmappedTargetPolicy = ERROR`); entidades nunca expuestas.

## Preguntas de compradores (Hito 4)

- **Endpoint público** `POST /api/buyer/orders/{orderId}/questions` (sin auth): 413 (>16 KB), 429 (10 intentos/min por IP), 400 (texto inválido o `orderItemId` de otra orden), 404 (orden inexistente), 409 (texto duplicado `OPEN`), 429 (máx 5 `OPEN`/orden). Los chequeos 404/400/409/429 van **bajo lock pesimista** (`SELECT ... FOR UPDATE`) sobre la orden — convención: el duplicado se evalúa antes que el cupo, ambos con el lock tomado.
- **Validación de texto** (`QuestionTextValidator`): no vacío, máx 2000 chars, sin caracteres de control salvo `\n`/`\t`. Se **persiste tal cual**; el escape es al renderizar (nunca `dangerouslySetInnerHTML`). La normalización (trim + case-fold) se usa solo para el chequeo de duplicado.
- **Ciclo de vida**: `OPEN → RESOLVED`. Se resuelve al responder (`POST /api/questions/{id}/answers`) o manualmente (`PATCH /api/questions/{id}/status` con `{"status":"RESOLVED"}`). Máximo una respuesta; reabrir → 400.
- **Ventana de 30 días**: toda consulta de preguntas (vendedor u Ops) está acotada a los últimos 30 días; una pregunta fuera de la ventana → `404`.
- **`unresolved=false` trae todo el historial de la ventana** (`QuestionRepository#findBySellerIdAndCreatedAtAfter`, sin filtro de status), no solo las `OPEN`: incluye preguntas `RESOLVED` dentro de los últimos 30 días, mismo límite de página y mismo alcance por vendedor del token que `unresolved=true`. Corregido en la auditoría de backend (ver "Auditoría de backend" más abajo); antes ambas ramas devolvían la misma query filtrada por `OPEN`.
- **Colas** (paginadas 50/página, máx 100, ordenadas por score): `GET /api/questions?unresolved=true` (vendedor) y `GET /api/ops/questions` (Ops, global). Muestran el **nombre** del comprador, nunca email ni teléfono.
- **Scoring** (`service/scoring/`, Strategy): una clase por criterio + `QuestionPriorityService` que agrega 0-100 y el nivel. Espera 1 pto/hora (tope 40), valor de orden 0/10/20 (≥50.000 / ≥200.000 ARS), keywords de reclamo 30 ("no llegó", "reembolso", "roto", "cancelar", "reclamo"; palabra completa, case/acento-insensitive), estado SHIPPED/DELIVERED 10. Niveles: LOW 0-24, MEDIUM 25-49, HIGH 50-74, CRITICAL 75+; empate → más antigua primero. Calculado al vuelo (no persistido) y expuesto con su desglose. **Para agregar una regla**: nuevo `@Component` que implemente `QuestionPriorityStrategy` y sumar su key al desglose del agregador.

## Notificaciones (Hito 5)

- **Cuándo se disparan**: al crear una pregunta cuyo score inicial es `HIGH` o `CRITICAL`, se publica un `QuestionEscalatedEvent`; el listener `@TransactionalEventListener(AFTER_COMMIT)` lo procesa solo si la transacción commiteó (así nunca se notifica una pregunta que se haya deshecho).
- **Canales (Strategy)**: cada canal es un `@Component` que implementa `NotificationChannel` (`name()` + `send(NotificationMessage)`). Hoy solo `EmailLogNotificationChannel` (logea el aviso). **Para agregar uno (Slack/SMS)**: crear la clase, ningún otro cambio — el dispatcher la descubre por el contexto de Spring.
- **Idempotencia y escalación** (`NotificationService`): registro por `(question, level, channel)`. No se repite un aviso ya **enviado con éxito** ni se avisa un nivel **menor o igual** a uno ya enviado (solo escalar hacia arriba); un envío que **falló** para ese mismo nivel sí se reintenta (un fallo no cuenta como "ya avisado"), hasta **3 intentos**. El mensaje nunca incluye datos del comprador (sin email/teléfono/nombre).
- **Job programado** (`@Scheduled(fixedRate = 60_000)`): reintenta envíos fallidos (mismo nivel) y reevalúa preguntas `OPEN` de los últimos 30 días, porque el puntaje de espera cambia con el tiempo y una pregunta puede escalar a HIGH/CRITICAL sin un evento nuevo.
- **Transacciones (corrección de bugs, plan §9.6)**: el listener `AFTER_COMMIT` usa `@Transactional(REQUIRES_NEW)` (la transacción original ya terminó; unirse a ella perdía el registro `Notification`). `QuestionReevaluationService` abre una transacción por pregunta con `TransactionTemplate` (no `@Transactional`: se llamaba a sí mismo y el proxy no aplicaba) y loguea los fallos en vez de tragarlos. Los tests que commitean datos reales (`NotificationCommitFlowTest`) deben limpiar lo que crean; los que borran preguntas deben borrar antes `notifications`.
- **Sin endpoint público**: las notificaciones son internas; ningún `GET` las dispara (el job es el único que reevalúa).

## Métricas (Hito 6)

- `GET /api/metrics/revenue` (solo SELLER): semana actual vs anterior (bloques de 7 días), variación % (`null` si la anterior es 0) y serie de 6 semanas. Cuenta órdenes `PAID`/`PREPARING`/`SHIPPED`/`DELIVERED` por fecha de creación; las sumas se agregan en la base (`SUM` por orden) y el armado de buckets es en código.
- **Cache**: solo revenue, con Caffeine (`spring-boot-starter-cache` + `caffeine`, TTL 5 min, clave = `sellerId`); **sin invalidación por cambio de estado** — la facturación tolera hasta 5 min de delay y la respuesta expone `calculatedAt`. Las preguntas van **siempre en vivo** (el backlog debe reflejar cambios al instante): conteos/promedios en la base (`COUNT`/`AVG`/`MIN`) y "urgente" en código reutilizando `QuestionPriorityService`.

## Vista Ops (Hito 7)

- **Rol OPS = solo lectura**: `GET /api/ops/questions` (cola global de pendientes, últimos 30 días, ordenada por score; muestra el **nombre** del comprador, nunca email ni teléfono) y `GET /api/ops/sellers/health` (una fila por seller, siempre en vivo). Un token OPS no puede responder/resolver preguntas ni cambiar órdenes; `/api/metrics/**` (endpoints de vendedor) le devuelve `403`.
- **Salud por vendedor** (`OpsHealthService` + `repository/ops/OpsHealthQueryRepository`): resumen de 30 días por seller — órdenes que facturan y revenue ARS (`PAID`/`PREPARING`/`SHIPPED`/`DELIVERED` por fecha de creación), preguntas abiertas, urgentes (HIGH/CRITICAL, en código con el scoring), antigüedad de la más vieja abierta y notificaciones `FAILED` bajo el tope de reintentos. Conteos/sumas agregados en la base (una query agrupada por tabla); el flag "urgente" se calcula con `QuestionPriorityService`. Sin cache.
- **Columna Variación** (`revenueVariationPercentage` en `SellerHealthResponse`): facturación de los últimos 7 días actuales vs los 7 días previos (bloque independiente de la ventana de 30 días del resto de la fila), reutilizando la misma fórmula que la variación de `MetricsService#revenueMetrics`; `null` cuando el bloque anterior facturó 0. Calculado en `OpsHealthService#revenueVariationBySeller` con una sola query agrupada (`OpsHealthQueryRepository#orderRevenueInRange`, 14 días) que se pliega en código en los dos bloques de 7 días.
- **`/actuator/metrics` solo Ops**: expuesto con `management.endpoints.web.exposure.include=health,metrics` y restringido en `SecurityConfig` (`hasRole("OPS")`); `/actuator/health` sigue público.

## Observabilidad y resiliencia (Hito 8)

- **`X-Correlation-Id`** (`CorrelationIdFilter`, precedencia más alta): todo request/response lleva el header (el del cliente si es válido — `[A-Za-z0-9_.:-]{8,128}` — o uno generado); se pone en el MDC (`correlationId`) para todos los logs de la request, incluidos los 401/403 de Spring Security. Nunca se loguean parámetros ni cuerpos. **Limitación conocida**: el job `QuestionNotificationJob` (`@Scheduled`) corre en un hilo propio del scheduler, sin MDC heredado de ninguna request — sus logs salen con `correlationId=none`. No se propaga el MDC a ese hilo.
- **Logs estructurados** (`logback-spring.xml`): patrón `key=value` (`level/logger/thread/correlationId`) para greppar en incidentes; el layout no referencia datos de request.
- **Seed de volumen** (`VolumeDataSeeder`, `SEED_VOLUME_ENABLED=true`, apagado por defecto): 200k órdenes/2 años para un seller aparte (`VolumeSeller`), para validar paginación/índices/métricas con datos grandes. Idempotente (salta si ya existe ese seller); inserta en lotes JDBC de 5k órdenes en transacciones cortas. También crea su usuario de login `SELLER` (`volumeseller@demo.test`, misma `APP_DEMO_PASSWORD`) para poder medir endpoints autenticados contra ese dataset.

## Frontend: CSP y cierre (Bloque 2.6)

- **Sin dependencias nuevas**: la CSP se implementa con un plugin de Vite propio (`frontend/vite-plugin-csp.ts`), sin agregar ningún paquete al stack aprobado.
- **Una sola fuente, igual en dev y build**: el plugin corre en `transformIndexHtml` (hook de Vite), así que genera la misma política tanto para `npm start` (dev server) como para `npm run build` (lo que termina sirviendo Spring/Docker). No agregar un `<meta http-equiv="Content-Security-Policy">` a mano en `index.html` — si hace falta cambiar la política, se edita `vite-plugin-csp.ts`.
- **`script-src` con hash, no `unsafe-inline`**: en dev, `@vitejs/plugin-react` inyecta un único `<script>` inline (preámbulo de React Refresh); el plugin calcula su hash `sha256` en cada transform y lo agrega a `script-src` en vez de usar `'unsafe-inline'`. En el build de producción no hay scripts inline, así que `script-src` queda en `'self'` sin hashes.
- **Sin `default-src` ni `style-src`** (ver [docs/adr/0002-csp-sin-style-src.md](docs/adr/0002-csp-sin-style-src.md)): el dev server inyecta el CSS de Tailwind vía un `<style>` creado por JS para HMR, que CSP trata como inline sin importar cómo se creó — no hay hash estable posible porque cambia en cada guardado. Se prioriza una política idéntica en dev/producción antes que una más estricta solo en producción.
- **`vite.config.mts`/`.mjs`/`.d.mts` son artefactos compilados**: existen porque `tsconfig.node.json` compila `vite.config.mts` (y ahora también `vite-plugin-csp.ts`) a JS; Vite con resolución de módulos de Node prioriza `.mjs`/`.mts` sobre `.ts` al buscar el archivo de config, así que **todo cambio en `vite.config.ts` o `vite-plugin-csp.ts` debe reflejarse también ahí** corriendo `npx tsc -b tsconfig.node.json --force` (nunca editar los `.mjs`/`.d.mts` a mano). `@types/node` no está en el stack aprobado: el plugin evita `node:crypto` usando Web Crypto (`globalThis.crypto.subtle`), disponible tanto en el proceso de Vite (Node 18+) como en el navegador.
- **Revisión final de convenciones** (checklist de este hito, sin cambios de comportamiento): se confirmó que la estructura por feature, las reglas de import (`shared` no importa de `features`/`app`; una feature usa otra solo vía su `index.ts`) y el diseño responsive mobile-first ya se cumplían en todas las pantallas de los Bloques 2.1 a 2.5 — no se encontraron desvíos que reorganizar.

## Arquitectura del frontend (Bloque 2, aplica desde el primer hito)

**Carpetas por feature, separando por responsabilidad:**

```
frontend/src/
  app/        # router, providers (QueryClient, auth context), layout y rutas protegidas
  features/   # auth, orders, questions, metrics, ops — cada una con api/, components/, hooks/ y pages/
  shared/     # cliente HTTP (axios), componentes genéricos, formato de fechas y montos
  test/       # utilidades de test (render con providers, mocks comunes)
```

Reglas de dependencia (una sola dirección: `app` → `features` → `shared`):
- `shared/` **no** importa de `features/` ni de `app/`.
- Una feature usa otra **solo** a través de su `index.ts` (barrel export); nunca un archivo interno de otra feature.
- Dentro de una feature: HTTP en `api/`, lógica de datos (TanStack Query, estado derivado) en `hooks/`, componentes de `components/`/`pages/` solo muestran (reciben datos vía props/hooks, sin fetch propio).
- Crear una carpeta (`api/`, `components/`, `hooks/`, `pages/`, `types/`) solo cuando hay algo que poner ahí; no dejar carpetas vacías.

### Convención de tipos

- **Modelos de negocio, DTOs, contratos de API y tipos reutilizados** van en `features/<feature>/types/`: `<nombre>.dto.ts` para los contratos de request/response de ese `api/*.ts` (ej. `orders.dto.ts` con `OrderSummary`/`OrderDetail`/`OrderPage`/`OrderListFilters`), `<nombre>.types.ts` para el resto del dominio reutilizado (ej. `orders.types.ts` con el enum `OrderStatus`, usado tanto por el DTO como por `orderStatusLabels.ts`). No crear `<nombre>.types.ts` si la feature no tiene un enum/tipo de dominio propio además de sus DTOs (ej. `metrics` solo tiene `metrics.dto.ts`).
- Los tipos compartidos entre varias features **sin un dueño claro** van en `shared/types/` (ej. `Tone`, usado por `StatusBadge`, `Change` y los mapas de labels de `orders`/`questions`).
- **No declarar tipos de negocio** dentro de componentes, páginas, hooks ni archivos de `api/`: esos archivos importan el tipo desde `types/` (`import type { OrderSummary } from '../types/orders.dto'`), nunca lo definen inline.
- **Props simples y no reutilizadas** (ej. `ButtonProps`, `MetricCardProps`, `OrderFiltersBarProps`) quedan en el mismo archivo del componente; se extraen a `types/` solo si son complejas o si más de un componente las necesita.
- **No crear archivos para alias triviales** ni para tipos de uso puramente local (ej. `AuthStatus`/`AuthContextValue` en `AuthContext.tsx`, o `RelativeAge` en `shared/format.ts`): quedan donde se usan.
- **Sin tipos duplicados entre features**: una feature usa los tipos de otra solo a través de su `index.ts` (ej. `ops` reexporta `QuestionPage` desde `features/questions`, no redeclara el tipo).
- Importar con `import type { X } from '...'` cuando el módulo solo aporta tipos (nunca mezclar un valor y un tipo bajo el mismo especificador sin la palabra `type`, salvo librerías externas como `react` donde mezclar `{ useState, type ReactNode }` es el patrón estándar).

## Estilo UX/UI del frontend (Bloque 2, aplica desde el primer hito)

Panel de gestión sobrio, **solo Tailwind** (sin librería de componentes ni de íconos):
- Fondo `gray-50`, texto `gray-900`; tarjetas y tablas blancas, borde `gray-200`, `rounded-lg`.
- Color principal `blue-700` (hover `blue-800`); ítem activo del menú: `bg-blue-50` + `text-blue-800`.
- Menú lateral fijo y contraíble (`w-60` / `w-16`), íconos SVG propios, agrupado por rol: vendedor ve "Resumen" (Métricas) y "Gestión" (Órdenes, Preguntas pendientes); Ops ve "Operaciones" (Preguntas, Vendedores). Al pie: email del usuario y "Salir".
- Barra superior fija con el nombre de la sección; para el vendedor suma buscador de comprador y botón "Responder preguntas" cuando esas pantallas existan.
- Contenido centrado `max-w-6xl`; login en tarjeta centrada angosta (sin el layout de menú).
- Toda pantalla con datos cubre 3 estados: carga, error (con "Reintentar") y vacío.
- Estados de orden/pregunta y niveles de prioridad: etiquetas de color que **incluyen el texto** (no solo color).
- Accesibilidad: `label` en cada campo, foco visible, errores con `role="alert"`, todo navegable por teclado.
- Textos de UI en español rioplatense.

**Responsive, mobile-first, de 360px a escritorio (breakpoints estándar de Tailwind `sm`/`md`/`lg`/`xl`), en todas las pantallas:**
- Menú lateral: oculto por defecto en mobile, se abre como panel superpuesto con un botón; se cierra al elegir opción, tocar afuera, o Escape. En escritorio (`lg:`+) queda fijo y contraíble.
- Barra superior: buscador y botón de acción se acomodan sin desbordar (se apilan/colapsan en mobile).
- Tarjetas y filtros: una columna en mobile. Tablas: scroll horizontal propio (`overflow-x-auto` en su contenedor), nunca la página entera.
- Botones y controles táctiles de tamaño cómodo (~40px de alto mínimo); la página nunca tiene scroll horizontal propio.

**Dónde viven estas reglas**: documentadas también en [plan.md](plan.md), sección "Bloque 2 → 0. Arquitectura y Estilo del Frontend". Se aplican desde el Bloque 2.1 (login) en adelante; cada feature nueva del Bloque 2 las sigue desde su primer commit, no se dejan para el final.

## Convenciones de capas y errores (Hito 1)

- Paquetes por capa: `controller`, `service`, `repository`, `dto`, `mapper` (dto/mapper se pueblan desde el Hito 2/3), más `domain` y `config`.
- Services concretos (sin `ServiceImpl`); interfaces solo con variación real de comportamiento.
- Inyección por constructor; prohibido `@Autowired` en campos.
- Lombok solo `@Getter` y constructores (`@NoArgsConstructor`/`@RequiredArgsConstructor`); prohibido `@Data`.
- Errores API como `ProblemDetail` (RFC 7807) centralizados en `GlobalExceptionHandler`.
- **Controllers no acceden a repositorios directamente**: todo controller pasa por un service, incluso para una sola consulta simple. Ejemplo: `MeController` no inyecta `AppUserRepository`; delega en `UserService#findAuthenticatedUser(UUID)` (lanza `401` si el usuario del JWT no existe). Mantiene la capa `controller` sin lógica de datos, consistente con el resto de los endpoints.

## Auditoría de backend (post Hito 8 / Bloque 2.6)

Auditoría completa de `backend/` contra este documento y el enunciado, resultado en [docs/BACKEND-AUDIT-REPORT.MD](docs/BACKEND-AUDIT-REPORT.MD). El usuario aprobó 4 de los 9 hallazgos para remediación inmediata (el resto queda documentado en el reporte, sin tocar hasta nueva aprobación):

- **H-1 (corregido, TDD)**: `GET /api/questions?unresolved=false` devolvía la misma cola `OPEN` que `unresolved=true` (bug: ambas ramas del service llamaban al mismo query filtrado). Test escrito primero (`QuestionControllerTest#unresolvedFalseIncludesResolvedQuestionsWithinTheSameWindowAndSellerScope`), confirmado en rojo, corregido agregando `QuestionRepository#findBySellerIdAndCreatedAtAfter` (sin filtro de status) y usándolo en `QuestionService#listSellerQueue` cuando `unresolvedOnly=false`.
- **M-2 (corregido)**: `NotificationService` tenía lógica duplicada entre `evaluateAndNotify(UUID)` y un método privado equivalente; unificado para que `evaluateAndNotify` cargue la pregunta y delegue en el único método compartido `notifyIfOpen(Question)` (también usado por `retryFailed()`). Sin cambio de comportamiento, verificado con `NotificationServiceTest` en verde.
- **L-1 (corregido)**: `MeController` consultaba `AppUserRepository` directamente; se extrajo `UserService#findAuthenticatedUser(UUID)` (nuevo archivo) y el controller ahora delega en el service.
- **M-1 (documentado, sin migrar)**: se evaluó migrar `QuestionResponse`/`SellerHealthResponse` a MapStruct; decisión del usuario fue **no migrar** y documentar el motivo (ver bullet "Mapeo entidad→DTO" arriba).
- Pendientes sin aprobar en esta ronda (ver el reporte para detalle): M-3 (excepción de notificación nunca lanzada en producción), M-4 (`backend/bin/` parcialmente trackeado en git), L-2 (query nativa de PostgreSQL), L-3 (gap cosmético de Javadoc), L-4 (sin `equals`/`hashCode` en entidades JPA).
- URLs sin verbos y códigos HTTP según convención (400/401/403/404/409/413/429) — aplica desde que existan endpoints (Hito 2+).
- **Mapeo entidad→DTO, MapStruct vs. manual**: `OrderMapper` (MapStruct, `unmappedTargetPolicy = ERROR`) cubre `Order`/`OrderItem`, que mapean casi 1:1 desde una sola entidad. `QuestionResponse` (`QuestionService#toResponse`) y `SellerHealthResponse` (`OpsHealthService#toRow`) se arman a mano con `new XxxResponse(...)` **a propósito**: combinan datos de múltiples fuentes que no son un mapeo directo de una entidad — score/nivel/breakdown calculados en runtime por `QuestionPriorityService` (nunca persistidos), `sellerName` resuelto aparte solo para la cola de Ops, y varias filas agregadas por seller en el caso de salud. MapStruct no aporta valor cuando la mayoría de los campos ya vienen pre-calculados por otro servicio; agregar un mapper ahí sería ceremonia sin beneficio. Si se agrega un DTO nuevo que sí mapea 1:1 desde una entidad, usar MapStruct como en `OrderMapper`.

### Frontend (`frontend/package.json`)

| Dependencia | Estado | Hito |
|---|---|---|
| React 18 + `react-dom` | ✅ | base |
| TypeScript | ✅ | base |
| Vite 5 | ✅ | base |
| `@vitejs/plugin-react` | ✅ | base |
| Vitest | ✅ | base |
| `@types/react`, `@types/react-dom` | ✅ | base |
| concurrently | ✅ | base |
| React Router (`react-router-dom`) | ✅ | 2.1 |
| axios | ✅ | 2.1 |
| Tailwind + `@tailwindcss/vite` (Tailwind v4, sin postcss.config, compatible con Vite 5; adelantado del Hito 3 porque el estilo UX/UI ya definido lo usa desde el login) | ✅ | 2.1 |
| React Testing Library (`@testing-library/react`) + `@testing-library/jest-dom` + `@testing-library/user-event` + jsdom (adelantado del Hito 8: primera pantalla con tests de UI) | ✅ | 2.1 |
| TanStack Query (`@tanstack/react-query`) | ✅ | 2.2 |
| Recharts | ✅ | 2.4 |
| ESLint 10 (flat config) + `@eslint/js` + `typescript-eslint` + `eslint-plugin-react-hooks` + `eslint-plugin-react-refresh` + `globals` (cubre guideline §13/§15, antes sin lint automatizado) | ✅ | auditoría frontend (H-1) |

### Nota sobre versiones

Los números de versión finales (MapStruct, `lombok-mapstruct-binding`, springdoc-openapi, Caffeine, Tailwind, etc.) se confirman contra el registro correspondiente (Maven Central / npm) recién al momento de agregarlos en `build.gradle`/`package.json`, respetando esta lista cerrada.

## CORS y health (Hito 0)

- Patrones de origen permitidos en `application.properties` (`cors.allowed-origin-patterns`): `https://*-3000.hrcdn.net`, `https://*-3000.*.hrcdn.net` y `http://localhost:3000`. El `*` de Spring sí cruza puntos (wildcard simple, no `AntPathMatcher` por segmentos), pero un solo `*` por patrón solo cubre una porción variable: `*-3000.hrcdn.net` ya usa su único `*` para el prefijo (`vm-<uuid>`) y exige que `-3000` esté seguido literalmente de `.hrcdn.net`, por lo que no matchea hosts con subdominios intermedios (ej. `vm-<uuid>-3000.us-vmprovider.projects.hrcdn.net`, donde tras `-3000` viene `.us-vmprovider.projects.hrcdn.net`). El segundo patrón agrega un `*` extra después de `-3000` para cubrir esos subdominios intermedios. Ambos siguen exigiendo terminar en `-3000` + `hrcdn.net` (puerto del frontend), no cualquier subdominio. Cubierto por `SecurityConfigTest` (`preflightAllowsMultiLevelHrcdnSubdomainOnPort3000`, `preflightRejectsOriginOutsideAllowedPatterns`).
- `CorsConfig` define un bean `CorsConfigurationSource` y registra un `CorsFilter` (orden más alto) que lo usa: como todavía no hay Spring Security, el source solo no se aplica; el filtro garantiza que CORS cubra también `/actuator/health`.
- El bean `CorsConfigurationSource` vive en `SecurityConfig` (desde el Hito 2); `CorsConfig` solo registra el `CorsFilter` de máxima precedencia que lo usa, para que CORS cubra también respuestas fuera del MVC (`/actuator/health`, 401/403 de seguridad).
- Actuator expone `health` (público) y `metrics` (solo rol OPS, desde el Hito 7): `management.endpoints.web.exposure.include=health,metrics` + `SecurityConfig` (`hasRole("OPS")`).

## Seguridad y auth (Hito 2)

- **Login**: `POST /api/auth/tokens` (email + password) → JWT **HS256** de **1 hora** con claims `role` (`SELLER`/`OPS`) y `sellerId`. Passwords con BCrypt en `app_users` (tabla separada del dominio: `seller_id` obligatorio si `SELLER`, nulo si `OPS`, CHECK de esquema).
- **Usuarios demo**: `tecnoshop@demo.test`, `modasur@demo.test`, `hogarfeliz@demo.test` (rol `SELLER`) y `ops@demo.test` (rol `OPS`); password `demo1234` (configurable con `APP_DEMO_PASSWORD`).
- **`sellerId` se deriva exclusivamente del token**; ningún endpoint lo acepta por parámetro/body. Recurso de otro vendedor → **404** (no 403).
- **Rate limit de login**: 5 intentos fallidos cada 15 min por email+IP (en memoria) → `429`.
- **Clave de firma**: `APP_JWT_SECRET` (mínimo 32 bytes); si falta, se genera una aleatoria al arrancar y los tokens no sobreviven un reinicio.
- **Rutas públicas**: `/`, `/index.html`, `/assets/**` (estáticos del Dockerfile), `/actuator/health`, `POST /api/auth/tokens`, `/api/buyer/**` (Hito 4), `/swagger-ui/**` y `/v3/api-docs/**` (apagables con `SWAGGER_ENABLED=false`). Todo lo demás bajo `/api/**` exige JWT.
- **Swagger con server relativo `"/"`**: `OpenApiConfig` fija `servers: ["/"]` para que Swagger UI pegue contra el mismo origen de la página. No quitarlo: sin eso springdoc expone el hostname interno del contenedor/VM y el navegador falla con `Failed to fetch` en entornos con proxy.
- **401/403 como `ProblemDetail`** y con headers CORS (el `CorsConfigurationSource` se aplica también a los entry points de Security).
- Token del frontend en `sessionStorage` (no cookies): ver `docs/adr/0001-jwt-en-sessionstorage.md`

## Frontend: login y navegación (Bloque 2.1)

- **Sesión**: `AuthProvider` (`features/auth/hooks/AuthContext.tsx`) guarda el usuario actual en memoria y el JWT en `sessionStorage` (vía `shared/api/httpClient.ts`). Al montar, si ya hay un token (ej. refresh de página) revalida contra `GET /api/me`; si falla, limpia el storage y manda a `/login`.
- **Caché por sesión**: `AuthProvider` hace `queryClient.clear()` en `login` y `logout`, para que datos de un vendedor nunca se vean en la sesión de otro (las claves de TanStack Query no incluyen `sellerId`). No quitarlo.
- **Cliente HTTP único**: `shared/api/httpClient.ts` es la única instancia de axios de la app; agrega el header `Authorization` en cada request y, ante un `401`, limpia el token y redirige a `/login` (sin que cada feature repita esa lógica).
- **Rutas** (`app/AppRouter.tsx`): `/login` es la única ruta pública. Todo lo demás pasa por `ProtectedRoute` (exige sesión y, opcionalmente, una lista de roles permitidos — sin sesión → `/login` guardando la ruta de origen; rol no permitido → `/`). `"/"` resuelve con `HomeRedirect` al home de cada rol (`postLoginPathForRole`: `SELLER` → `/metrics`, `OPS` → `/ops/questions`).
- **Layout** (`app/AppLayout.tsx`): menú lateral agrupado por rol (`app/navConfig.ts`), fijo y contraíble en escritorio (`lg:`+), panel superpuesto (overlay, cierre con click afuera o Escape) en mobile; barra superior con el nombre de la sección actual (`SECTION_TITLES`/`ICONS_BY_PATH` ya cubrían `/ops/questions` y `/ops/sellers` desde este hito, sin cambios en el layout al completar el Bloque 2.5).
- **Nombre de la app por rol** (`appNameForRole` en `AppLayout.tsx`): la marca del sidebar y el título de pestaña (`shared/useDocumentTitle.ts`, segundo parámetro `appName`) muestran "Panel del vendedor" para `SELLER` y "Operaciones" para `OPS`; el login (sin rol aún) usa un título de pestaña standalone (`useDocumentTitle('Ingresar', '')`) sin concatenar nombre de app.
- **Para agregar una pantalla nueva**: crear la feature (`features/<nombre>/`), agregar su ruta en `AppRouter.tsx` envuelta en `AppLayout` + `ProtectedRoute`, y su entrada en `navConfig.ts` si debe aparecer en el menú. No tocar `ProtectedRoute` ni `httpClient` para esto.
- **Tests**: `features/auth/pages/LoginPage.test.tsx` cubre login exitoso (seller y ops, con su redirect correspondiente), `401` y `429` con mensaje accesible (`role="alert"`). `src/App.test.tsx` cubre el redirect a `/login` sin sesión y el flujo autenticado de punta a punta. `test/renderWithProviders.tsx` es el helper común (envuelve con `MemoryRouter` + `QueryClientProvider` + `AuthProvider`); se mockea `httpClient.get/post/patch` con `vi.spyOn`, nunca la red real.
- **`package.json` tiene `"type": "module"`**: necesario porque `@tailwindcss/vite` es ESM-only; sin esta declaración, Vite 5 intenta cargar `vite.config.ts` como CJS (al no estar marcado el paquete como ESM) y la resolución del plugin falla. No quitar esta línea.

## Frontend: órdenes (Bloque 2.2)

- **Fuente de la verdad del dominio**: los tipos de `features/orders/api/ordersApi.ts` (`OrderStatus`, `OrderSummary`, `OrderDetail`, `OrderItem`, `OrderPage`) reflejan 1:1 los DTOs del backend (`OrderSummaryResponse`, `OrderDetailResponse`, `OrderItemResponse`, `OrderService.OrderPage`). Si un DTO del backend cambia, actualizar este archivo en el mismo cambio. `buyerEmail` (en `OrderSummary`/`OrderDetail`) es dato de contacto del propio comprador del vendedor: solo se expone en estos endpoints seller-scoped (nunca en una respuesta de Ops, como `QuestionResponse`, que lo omite a propósito) y nunca se loguea (`CorrelationIdFilter` solo loguea id/método/path, nunca params ni bodies).
- **Datos vía TanStack Query** (`features/orders/hooks/`): `useOrders(filters)` (lista, `placeholderData: keepPreviousData` para no parpadear al paginar), `useOrder(id)` (detalle) y `useUpdateOrderStatus(orderId)` (mutación: al tener éxito, escribe el detalle en caché con `setQueryData` e invalida todas las queries `['orders', ...]` para que el listado se actualice la próxima vez que se vea). `QueryProvider` (`app/QueryProvider.tsx`) crea el único `QueryClient` de la app.
- **Filtros en la URL** (`useOrderFilters`, sobre `useSearchParams`): `status`, `buyer` (texto libre por nombre, email **o N° de orden** — el código corto que se ve en la tabla —, con debounce de 400ms en `OrderFiltersBar` antes de propagarse), `from`, `to` y `cursor` viven en el querystring (compartible, sobrevive un refresh). Cambiar cualquier filtro que no sea el cursor vuelve a la primera página. El botón "Limpiar filtros" (`clearFilters`) resetea la URL entera y la pila de cursores. Como la API solo devuelve `nextCursor` (paginado hacia adelante), el hook mantiene una pila de cursores ya vistos en memoria para poder ofrecer también "Anterior" sin pedírselo al backend.
- **Filtros aplicados visibles** (`OrderFiltersBar#filterControlClasses`): cualquier control (select u input) con valor se marca con borde `blue-700` y fondo `blue-50`; esto depende solo del valor (no del foco), así que se mantiene al perder el foco y tras recargar la página (el valor viene de la URL). El anillo de foco por teclado (`focus-visible:ring-2 focus-visible:ring-blue-700`) es una utilidad aparte, siempre visible.
- **Máquina de estados en el frontend** (`features/orders/components/orderStatusLabels.ts`): `NEXT_STATUSES` espeja `Order#transitionTo` del backend **solo para decidir qué botones mostrar**; el backend sigue siendo la única fuente de verdad (una transición inválida o un conflicto de versión igual responde `409`, mostrado como error inline). `STATUSES_REQUIRING_CONFIRMATION` (`CANCELLED`, `RETURNED`) dispara `shared/components/ConfirmDialog.tsx` antes de ejecutar la mutación.
- **Páginas**: `OrderListPage` (filtros + tabla + paginado, estados carga/error/vacío) y `OrderDetailPage` (datos de la orden + ítems + acciones de estado), ambas bajo `AppLayout`/`ProtectedRoute` en `app/AppRouter.tsx` (`/orders` y `/orders/:id`).
- **Componentes compartidos nuevos** (reutilizables por futuras features, no solo `orders`): `shared/components/StatusBadge.tsx` (etiqueta color+texto genérica), `shared/components/ConfirmDialog.tsx` (modal de confirmación), `shared/components/QueryStateView.tsx` (`LoadingView`/`ErrorView`/`EmptyView`), `shared/format.ts` (`formatArs`/`formatDateTime`). `shared/components/Button.tsx` ahora soporta `variant="primary"|"secondary"` y reenvía `ref` (lo usa `ConfirmDialog` para el foco inicial).
- **Para agregar una acción de cambio de estado nueva**: solo tocar `NEXT_STATUSES`/`STATUSES_REQUIRING_CONFIRMATION` en `orderStatusLabels.ts`; `OrderStatusActions` ya itera sobre esa tabla.
- **Tests**: `OrderListPage.test.tsx` (éxito, vacío, error+reintentar, filtro refleja en la URL/refetch, paginado con cursor) y `OrderDetailPage.test.tsx` (detalle con ítems y acciones, error+reintentar, transición directa, transición con confirmación —incluye cancelar el diálogo—, conflicto `409`, sin acciones en estado terminal; mockea también el GET de preguntas de la orden vía `mockOrderGet`, ya que el detalle ahora las carga).

## Frontend: preguntas (Bloque 2.3)

- **Fuente de la verdad del dominio**: los tipos de `features/questions/api/questionsApi.ts` (`Question`, `ScoreBreakdown`, `PriorityLevel`, `QuestionStatus`, `QuestionPage`) reflejan 1:1 `QuestionResponse`/`QuestionPageResponse`/`ScoreBreakdown`/`PriorityLevel` del backend. El `breakdown` se muestra siempre (no solo el score total), vía `ScoreBreakdownDetail`.
- **Integración con `orders`**: `OrderDetailPage` (feature `orders`) importa `OrderQuestionList` únicamente desde `features/questions` (su `index.ts`), nunca un archivo interno — respeta la regla de import entre features.
- **Texto de comprador no confiable**: `QuestionCard` renderiza `question.text`/`question.answer` como texto plano de React (nunca `dangerouslySetInnerHTML`); el escape es automático. No agregar renderizado HTML a preguntas/respuestas sin revisar esta convención primero.
- **Responder vs. resolver**: `QuestionCard` muestra un formulario (`useAnswerQuestion`) solo si la pregunta está `OPEN`; responder la resuelve automáticamente en el backend. "Marcar como resuelta" (`useResolveQuestion`) no requiere texto. Ambas mutaciones invalidan `['questions', 'queue']` (preguntas siempre en vivo, sin cache) y actualizan en caché la lista de la orden (`['questions', 'order', orderId]`) sin esperar un refetch.
- **Cola de pendientes** (`PendingQuestionsPage`, ruta `/questions`): `useQuestionQueue` con paginado offset (`page`/`size`, 50 por página, igual que el backend), ordenada por score descendente (ya resuelto por el backend); cada fila enlaza a `/orders/:id` con el código corto de la orden.
- **Para agregar una regla de scoring visible en el frontend**: solo tocar `ScoreBreakdownDetail` si cambian los campos de `ScoreBreakdown` (debe reflejar 1:1 el record del backend); no hay lógica de cálculo en el frontend, todo el score llega calculado.
- **Tests**: `OrderQuestionList.test.tsx` (vacío, error+reintentar, pregunta abierta con form, pregunta resuelta sin form, responder resuelve, resolver sin responder, conflicto `409` al responder una ya resuelta) y `PendingQuestionsPage.test.tsx` (cola ordenada, vacío, error+reintentar, link a la orden, paginado por página).

## Frontend: métricas (Bloque 2.4)

- **Home del vendedor**: `MetricsPage` (ruta `/metrics`) es ahora el destino de `postLoginPathForRole('SELLER')` (antes `/orders`, usado como fallback mientras esta pantalla no existía).
- **Fuente de la verdad del dominio**: `features/metrics/api/metricsApi.ts` (`RevenueMetrics`, `WeeklyRevenuePoint`, `QuestionMetrics`) refleja 1:1 `RevenueMetricsResponse`/`QuestionMetricsResponse` del backend.
- **Política de cache espejada en el cliente**: `useRevenueMetrics` fija `staleTime: 5 * 60 * 1000` porque el backend ya cachea esa respuesta 5 min por vendedor (evita refetches del cliente que solo devolverían el mismo valor cacheado); `useQuestionMetrics` no tiene `staleTime` porque el backend la sirve siempre en vivo. Ambas muestran su `calculatedAt`.
- **Gráfico** (`RevenueChart`, Recharts `LineChart`): eje Y con `domain={[0, 'auto']}` (siempre arranca en 0, por requerimiento de UX), tooltip y ticks formateados en ARS (`formatArs`), eje X con la fecha corta de inicio de cada semana (zona `America/Argentina/Buenos_Aires`). Recibe `weeklySeries` tal cual la devuelve el backend (más antigua primero).
- **Cards** (`MetricCard`, genérica label/valor/hint): facturación (semana actual, semana anterior con variación % — "sin datos" si la semana anterior facturó 0, por `variationPercentage: null`) y preguntas (sin resolver, urgentes, antigüedad de la más vieja sin resolver, tiempo promedio de respuesta — "sin respuestas todavía" si es `null`). Una sola columna en mobile (`grid-cols-1 sm:grid-cols-2`).
- **Para agregar una métrica nueva**: agregar el campo al DTO del backend y a los tipos de `metricsApi.ts` en el mismo cambio, y una `MetricCard` más en `MetricsPage`; no crear un fetch nuevo si el dato ya viene en `revenue`/`questions`.
- **Tests**: `MetricsPage.test.tsx` (cards + gráfico con datos, variación nula cuando la semana anterior facturó 0, error+reintentar de facturación, error+reintentar de preguntas, placeholder de tiempo de respuesta sin datos).

## Frontend: vista Ops (Bloque 2.5)

- **Home de Ops**: `postLoginPathForRole('OPS')` ya apuntaba a `/ops/questions` desde el Bloque 2.1; este hito reemplaza los `PlaceholderPage` de `/ops/questions` y `/ops/sellers` en `AppRouter.tsx` por `OpsQuestionsPage`/`SellersHealthPage` reales (se borró `app/PlaceholderPage.tsx`, ya sin usos).
- **Reutilización entre features**: `OpsQuestionsPage` reutiliza `PRIORITY_LEVEL_LABELS`/`PRIORITY_LEVEL_TONES` y el tipo `QuestionPage` exportados desde `features/questions` (su `index.ts`), en vez de duplicar los mapas de etiqueta/tono — respeta la regla de que una feature solo usa otra vía su barrel.
- **Sin link a detalle de orden**: a diferencia de `PendingQuestionsPage` (vendedor), `OpsQuestionsPage` muestra el código corto de la orden como texto plano, no como link: `/orders/:id` es una ruta `allowedRoles={['SELLER']}` en `ProtectedRoute`, así que un token Ops nunca podría abrirla.
- **Siempre en vivo**: ambos hooks (`useOpsQuestionQueue`, `useSellersHealth`) no fijan `staleTime`, igual que sus equivalentes del backend (`GET /api/ops/questions` y `GET /api/ops/sellers/health` nunca cachean), consistente con la regla de que el backlog de preguntas y la salud operativa reflejan cambios inmediatamente.
- **Salud por vendedor** (`SellersHealthPage`): una tabla con una fila por seller (`SellerHealth`, 1:1 con `SellerHealthResponse` del backend); `urgentOpenQuestions`/`failedNotifications` en 0 se muestran como texto gris simple, solo se usa `StatusBadge` (rojo/amarillo) cuando hay algo que atender, para no generar ruido visual en vendedores sanos.
- **Para agregar una columna nueva a la salud por vendedor**: agregar el campo al DTO del backend (`SellerHealthResponse`) y a `SellerHealth` en `opsApi.ts` en el mismo cambio, y una columna más en la tabla de `SellersHealthPage`.
- **Tests**: `OpsQuestionsPage.test.tsx` (cola ordenada sin link a la orden, vacío, error+reintentar, paginado contra `/api/ops/questions`) y `SellersHealthPage.test.tsx` (fila por seller con sus métricas, vacío, error+reintentar).

## Frontend: mejoras UX en listados y detalle de orden

Siete mejoras implementadas de a una (con pausas para verificación en desktop y 375px) sobre pantallas ya existentes de los bloques anteriores. Plan completo en [plan.md](plan.md), sección "9. MEJORAS".

- **Skeletons** (`shared/components/Skeleton.tsx`): `TableSkeleton`, `CardListSkeleton`, `OrderDetailSkeleton`, `MetricsSkeleton` reemplazan el spinner genérico (`LoadingView`) en toda pantalla con datos remotos. Cada uno tiene la forma de su contenido final (filas de tabla, tarjetas, secciones del detalle) para reducir el salto visual al terminar de cargar.
- **`totalCount` en órdenes**: `OrderRepository#countBySeller` agrega un `COUNT` con los mismos filtros que `findPageBySeller` (sin el cursor); `OrderService.OrderPage` pasó de `(orders, nextCursor)` a `(orders, nextCursor, totalCount)` — cambio aditivo. El frontend (`OrderPage` en `ordersApi.ts`) ahora puede mostrar "Página X de Y" también en la paginación por cursor, calculando `totalPages` como `ceil(totalCount / PAGE_SIZE)`.
- **Paginación unificada** (`shared/components/Pagination.tsx`): reemplaza al anterior `OffsetPagination.tsx` (eliminado). Es el **único** componente de paginación de la app, usado de forma idéntica por `OrderListPage`, `PendingQuestionsPage` y `OpsQuestionsPage` — mismas props (`page/totalPages/hasPreviousPage/hasNextPage/onPrevious/onNext/isFetching`). Cada pantalla calcula sus propios números (cursor-based para Órdenes, offset-based para Preguntas) y se los pasa ya resueltos.
- **Paginación simplificada (Hito P)**: se quitó el texto "Mostrando A–B de N" (y con él, `shared/components/PageRangeInfo.tsx`, eliminado junto con las props `rangeStart`/`rangeEnd`/`total` de `Pagination` y de las tres pantallas que las calculaban) — solo queda "Página X de Y". Los botones "Anterior"/"Siguiente" son ahora simétricos (ambos `variant="secondary"`, mismo tamaño; antes "Siguiente página" era `primary`); en mobile y desktop el layout es una sola fila `justify-between` (Anterior · "Página X de Y" · Siguiente), deshabilitados —no ocultos— en los extremos.
- **Tamaño de página fijo en 10**: se evaluó e implementó primero un selector 10/20/50 con default 20 (`PageSizeSelect.tsx` + `setPageSize` en `useOrderFilters`); tras probarlo en la app se decidió **revertir a un tamaño fijo de 10 sin selector** en las tres pantallas, por ser más simple y más consistente entre Órdenes y Preguntas. `PageSizeSelect.tsx` fue eliminado; `useOrderFilters` ya no tiene `size`/`setPageSize`. Si se reconsidera un selector a futuro, agregarlo al componente único `Pagination` (no duplicarlo por pantalla).
- **Scroll al tope al paginar** (`shared/useScrollToTopOnChange.ts`): hook genérico, recibe cualquier valor que cambie con la página (p. ej. `currentPage` en Órdenes, `page` en Preguntas) y dispara `window.scrollTo({ top: 0, behavior: 'smooth' })` en cada cambio. Las filas de `OrderTable`/`QuestionQueueTable` son stateless, así que no hay otro estado (selección, modales) que limpiar al cambiar de página.
- **Spacing del detalle de orden** (`OrderDetailPage.tsx`): una sola escala (`gap-6` entre secciones hermanas, `gap-3`/`gap-4` dentro de cada una) en vez de una mezcla de `mt-4`/`mt-6`/`mb-3` que dejaba la sección "Preguntas" pegada a la tabla de ítems.
- **Cards responsive bajo `md`** (`OrderTable.tsx`, `QuestionQueueTable.tsx`): cada tabla renderiza dos vistas — `<table>` real (`hidden md:block`) y una lista de tarjetas (`<ul>`, `md:hidden`) — nunca ambas visibles a la vez en un navegador real (en jsdom sí están ambas en el DOM, por eso los tests que buscan texto único usan `getAllByText`/`within(screen.getByRole('table'))` para no chocar con duplicados). Tarjeta de orden: código + badge de estado, fecha, comprador + total, botón "Ver detalle" de ancho completo. Tarjeta de pregunta: celda de orden (link o texto según la pantalla) + badge de prioridad, fecha, texto truncado (`line-clamp-2`), comprador.
- **Para agregar una cuarta pantalla paginada**: reutilizar `Pagination` tal cual (no crear una variante), y si la tabla asociada necesita vista mobile, seguir el mismo patrón `hidden md:block` / `md:hidden` de `OrderTable`/`QuestionQueueTable`.
- **Tests actualizados**: `OrderListPage.test.tsx`, `PendingQuestionsPage.test.tsx`, `OpsQuestionsPage.test.tsx` ganaron casos para "Página X de Y"/rango con tamaño fijo 10 y para el scroll al paginar; se quitaron los casos del selector de tamaño (ya no existe). `window.scrollTo` se stubea en `test/setup.ts` (jsdom no lo implementa).