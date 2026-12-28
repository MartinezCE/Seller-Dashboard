# Seller Dashboard

> **Challenge técnico**: este proyecto es la resolución de un challenge técnico (Seller Dashboard).

App full stack donde los vendedores ven sus órdenes, responden preguntas de compradores y consultan métricas básicas de su tienda.

- **Backend**: Java 17 + Spring Boot 3.2.5 (Gradle), H2 en memoria (modo PostgreSQL) con Flyway. Corre en el puerto **8080**.
- **Frontend**: React 18 + TypeScript + Vite. Corre en el puerto **3000**.

## Requisitos

- Java 17, Gradle y Node.js instalados (el script `setup.sh` verifica que estén presentes).
- Docker (opcional): solo para el build de la imagen de producción; no es necesario para desarrollo.

## Arranque en un solo comando

Desde `frontend/`:

```bash
npm install && npm start
```

`npm install` instala las dependencias del frontend y compila el backend (vía hook `preinstall`). `npm start` levanta backend (`gradle bootRun`) y frontend (`vite`) juntos con concurrently. La pantalla inicial es el login (ver sección "Frontend: login y navegación").

## Levantar la app

Desde `frontend/`:

```bash
npm start
```

Levanta backend (`gradle bootRun`) y frontend (`vite`) juntos con concurrently. La pantalla inicial es el login (ver sección "Frontend: login y navegación").

## Docker (build de producción)

El `Dockerfile` de la raíz es multi-stage: compila el frontend a estáticos (Node), los empaqueta en el classpath de Spring Boot y genera un único jar servido en el puerto 8080. No reemplaza a H2 (sigue embebida) ni cambia el flujo de desarrollo (`npm start` sigue siendo frontend:3000 + backend:8080 por separado).

```bash
# Build de la imagen (desde la raíz del repo)
docker build -t seller-dashboard .

# Correr el contenedor (frontend + backend en el puerto 8080)
docker run --rm -p 8080:8080 seller-dashboard
```

La app queda disponible en `http://localhost:8080`.

> **⚠️ El Dockerfile no se probó con `docker build`**: esta plataforma de desarrollo no tiene Docker disponible. En su lugar se validó manualmente, ejecutando en secuencia y en una copia limpia (respetando `.dockerignore`) los mismos comandos que corre cada instrucción del Dockerfile:
>
> - **Stage 1 (frontend)**: `npm ci --ignore-scripts` + `npm run build` sobre una copia de `frontend/` sin `node_modules/` ni `dist/` — generó `dist/` correctamente.
> - **Stage 2 (backend)**: `gradle bootJar --no-daemon -x test` sobre una copia de `backend/` (`build.gradle`, `settings.gradle`, `src/`) con el `dist/` del paso anterior copiado a `src/main/resources/static` — generó el jar sin errores. Se usó Gradle 8.14 + JDK 17 local (misma versión que la imagen `gradle:8.14-jdk17` del Dockerfile), ya que no se pudo correr la imagen Alpine de la base original.
> - **Stage 3 (runtime)**: se copió el jar resultante a un directorio sin ningún archivo `.env` y se arrancó con `java -jar app.jar`. Resultado: arranca igual que sin Docker (genera una clave JWT aleatoria por `APP_JWT_SECRET` ausente, corre el seed de demo) y responde:
>   - `GET /` → `200` (sirve `index.html`).
>   - `GET /orders/123` (ruta interna del frontend recargada directa) → `200`, forwardeada a `index.html` por `SpaFallbackController`.
>   - `GET /actuator/health` → `200 {"status":"UP"}`.
>   - `POST /api/auth/tokens` con credenciales demo → `201` con JWT válido.
>   - `GET /api/orders` sin token → `401` (no se ve afectado por el fallback).
>
> **No verificado** (requiere Docker real, no se pudo probar en este entorno): que el `docker build` en sí complete sin errores de permisos/red/capas, que las imágenes base (`node:20-alpine`, `gradle:8.14-jdk17`, `eclipse-temurin:17-jre-alpine`) existan y se descarguen tal cual están tageadas, y el comportamiento exacto dentro de un contenedor real (red, usuario, filesystem).

## Uso de IA

> Sección reservada para dos casos reales del desarrollo del proyecto, a completar con el usuario:
>
> 1. (Pendiente) Un caso donde se modificó o rechazó una sugerencia de la IA, y el motivo.
> 2. (Pendiente) Un caso donde la IA detectó algo que se le había pasado al usuario.

Más detalle en [AI_LOG.md](./docs/IA_LOG.md).

## Tests

Desde `frontend/`:

```bash
npm test
```

Corre un test de cada lado: Vitest en el frontend y JUnit (`ApplicationTest`) en el backend.

## Puertos y conexión

- Frontend: `http://localhost:3000`
- Backend: `http://localhost:8080`
- El frontend deriva la URL del backend en runtime reemplazando `3000` por `8080` en `window.location.host` (ver `frontend/src/config/api.ts`).
- Health check del backend: `GET /actuator/health` (público).

## Modelo de datos

Esquema versionado con Flyway (`backend/src/main/resources/db/migration/`). H2 **en memoria** en modo PostgreSQL; `ddl-auto=validate` (Hibernate solo valida, el esquema lo gestiona Flyway).

Tablas de dominio: `sellers`, `buyers`, `products`, `orders`, `order_items`, `questions`, `notifications` (entidad `Notification` desde el Hito 5).

**Convención multi-tenant**: toda tabla de negocio lleva `seller_id`. La PK es el `id` solo y `(id, seller_id)` es `UNIQUE`; las **claves foráneas entre tablas de negocio son compuestas e incluyen `seller_id`**. Así, la base misma rechaza referencias cruzadas: un `order_item` no puede apuntar a un `product` de otro vendedor, ni una `order` a un `buyer` ajeno.

Otras convenciones:

- IDs `UUID` en toda entidad de negocio.
- `orders.version` para locking optimista; estados de orden: `CREATED → PAID → PREPARING → SHIPPED → DELIVERED`, `CANCELLED` solo antes de `SHIPPED`, `RETURNED` solo después de `DELIVERED`.
- `orders.currency` fija en `ARS`; montos en `NUMERIC(14,2)`.
- La referencia opcional de una pregunta apunta a un **ítem de la orden** (`questions.order_item_id`), con `UNIQUE (id, order_id)` en `order_items` y FK compuesta `(order_item_id, order_id)` en `questions`: la base rechaza un ítem de otra orden.
- Índices en `orders(seller_id, created_at, status)` y `orders(seller_id, buyer_id)`.

## Datos de ejemplo (seed)

`DevDataSeeder` (activo por defecto) carga 3 vendedores con 6 compradores, 6 productos y 12 órdenes de estados variados cada uno, con fechas relativas a "hoy" (nunca quedan viejas). Además crea los **usuarios de login demo** (ver sección Autenticación). `VolumeDataSeeder` (Hito 8) carga 200k órdenes/2 años para un seller adicional, para validar paginación e índices con datos grandes; está **apagado por defecto** y se activa con `SEED_VOLUME_ENABLED=true`. Es idempotente (salta si el seller de volumen ya existe) e inserta por lotes JDBC de 5k órdenes dentro de transacciones cortas.

## Autenticación (Hito 2)

Login real con JWT **HS256** y expiración de **1 hora**. El `sellerId` y el rol se derivan **exclusivamente de los claims del token**: ningún endpoint acepta `sellerId` por parámetro ni por body.

- **Usuarios demo** (password `demo1234`, configurable con `APP_DEMO_PASSWORD`):
  - `tecnoshop@demo.test`, `modasur@demo.test`, `hogarfeliz@demo.test` (rol `SELLER`, cada uno ligado a su vendedor).
  - `ops@demo.test` (rol `OPS`, sin `seller_id`, solo lectura).
- **Tabla `app_users`**: separada del dominio de negocio (no es `sellers` ni `buyers`), password con **BCrypt**, rol `SELLER`/`OPS`; constraint a nivel de esquema: `seller_id` obligatorio si `SELLER`, nulo si `OPS`.
- **Clave de firma**: variable `APP_JWT_SECRET` (mínimo 32 bytes). Si no está, se genera una aleatoria al arrancar y los tokens no sobreviven un reinicio (válido para demo).
- **Rate limit de login**: 5 intentos fallidos cada 15 minutos por combinación email+IP → `429` (bloqueo temporal en memoria).
- **Errores**: `400` body inválido, `401` credenciales inválidas o token ausente/inválido/expirado, `429` demasiados intentos — todos como `ProblemDetail`.

### Cómo loguearse y llamar a la API (curl)

```bash
# 1) Login: obtener el token (ajustar el host según el entorno)
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/tokens \
  -H "Content-Type: application/json" \
  -d '{"email":"tecnoshop@demo.test","password":"demo1234"}' \
  | sed -E 's/.*"accessToken":"([^"]+)".*/\1/')

# 2) Llamar a un endpoint protegido con el token
curl -s http://localhost:8080/api/me \
  -H "Authorization: Bearer $TOKEN"
```

Respuesta del login: `{"accessToken":"<jwt>","tokenType":"Bearer","expiresIn":3600}`.

### Swagger / OpenAPI

Swagger UI público en `/swagger-ui/index.html` y spec en `/v3/api-docs`, documentando los códigos de error por endpoint. Se apaga con `SWAGGER_ENABLED=false`.

**Nota (entornos con proxy)**: el spec OpenAPI declara un único server de URL relativa `"/"` (en `OpenApiConfig`), de modo que Swagger UI pega contra el mismo origen desde el que se abrió la página. Sin esto, springdoc genera la URL interna del contenedor/VM (ej. `http://...vm-provider.internal`) y el navegador falla con `Failed to fetch`. Para probar endpoints protegidos: botón **Authorize** → pegar el `accessToken` del login (el esquema `bearerAuth` ya está declarado).

### Rutas públicas vs protegidas

- **Públicas (solo método GET)**: `/`, `/index.html`, `/assets/**` (estáticos que sirve el Dockerfile), `/actuator/health`, `/swagger-ui/**` y `/v3/api-docs/**` (si `SWAGGER_ENABLED=true`), y **cualquier otra ruta GET que no empiece con `/api`, `/actuator`, `/swagger-ui` ni `/v3`** (ver "Fallback SPA" abajo). `POST /api/auth/tokens` y `POST /api/buyer/**` (Hito 4) son públicos solo para ese método.
- **Protegidas**: todo lo demás bajo `/api/**` requiere JWT válido. Recurso de otro vendedor → `404` (no `403`, para no filtrar existencia). `/api/ops/**` exige además rol `OPS`. Cualquier método que no sea `GET` sobre una ruta no-API (ej. `POST /orders/123`) también requiere JWT.
- **CORS**: orígenes `https://*-3000.hrcdn.net`, `https://*-3000.*.hrcdn.net` (el segundo `*` cubre hosts de VM con subdominios extra entre `-3000` y `hrcdn.net`, ej. `vm-<uuid>-3000.us-vmprovider.projects.hrcdn.net`; un solo `*` por patrón no alcanza para cubrir a la vez el prefijo variable y esos subdominios intermedios) y `http://localhost:3000`, métodos `GET/POST/PATCH`, headers `Authorization` y `Content-Type`. Configurado vía `CorsConfigurationSource` explícito que **también cubre las respuestas 401/403 de Spring Security** (sin esto el navegador no podría leer esos errores).

### Fallback SPA

`SpaFallbackController` reenvía (`forward:/index.html`) cualquier ruta `GET` que no matchee `/api/**`, `/actuator/**`, `/swagger-ui/**`, `/v3/api-docs/**` ni archivos estáticos (cualquier segmento con un punto, ej. `/assets/app.js`, `/favicon.ico`). Esto permite recargar una ruta interna del frontend (ej. `/orders/123`, cuando exista React Router en el Bloque 2) sin que el servidor devuelva `404`. `/api/**` y `/actuator/**` no se ven afectados: siguen respondiendo sus propios `401`/`404` sin pasar por este controller. Solo `GET` es público en rutas no-API; un `POST`/`PATCH`/etc. sobre una ruta no reservada cae en `anyRequest().authenticated()` y responde `401`. Cubierto por `SpaFallbackControllerTest`.

El frontend guarda el token en `sessionStorage` (no cookies); ver decisión en `docs/adr/0001-jwt-en-sessionstorage.md`.

## Órdenes (Hito 3)

Endpoints del vendedor bajo `/api/orders` (JWT requerido, `sellerId` siempre del token):

- `GET /api/orders` — listado paginado por **cursor** (20 por página por defecto, máximo 100). Ventana por defecto: últimos 30 días. Filtros: `status`, `buyer` (texto libre: substring case-insensitive en nombre o email del comprador, o prefijo del id de la orden — el código corto que se ve en la tabla —, siempre acotado al vendedor del token), `from`, `to`. La respuesta trae `orders` y `nextCursor` (si hay más páginas). Cada orden incluye `buyerEmail`: dato de contacto del propio comprador del vendedor, expuesto únicamente en estos endpoints (nunca en una vista de Ops) y nunca escrito en logs.
- `GET /api/orders/{id}` — detalle con ítems, total, `version` y `buyerEmail`. Orden de otro vendedor → `404`.
- `PATCH /api/orders/{id}/status` — cambio de estado con **control de concurrencia optimista** (columna `version`); transición inválida o conflicto de escritura simultánea → `409`.

Máquina de estados: `CREATED → PAID → PREPARING → SHIPPED → DELIVERED`; `CANCELLED` solo antes de `SHIPPED`; `RETURNED` solo después de `DELIVERED`. Validada en el service (no en el DTO).

Montos en **ARS** (`NUMERIC(14,2)`); fechas con zona `America/Argentina/Buenos_Aires`.

### Ejemplos curl (órdenes)

```bash
# Listar órdenes (página 1, tamaño 20 por defecto)
curl -s "http://localhost:8080/api/orders" -H "Authorization: Bearer $TOKEN"

# Filtrar por estado y paginar con cursor
curl -s "http://localhost:8080/api/orders?status=PAID&size=10" -H "Authorization: Bearer $TOKEN"

# Detalle de una orden
curl -s "http://localhost:8080/api/orders/<orderId>" -H "Authorization: Bearer $TOKEN"

# Cambiar estado (PAID -> PREPARING)
curl -s -X PATCH "http://localhost:8080/api/orders/<orderId>/status" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"status":"PREPARING"}'
```

## Preguntas de compradores (Hito 4)

Los compradores dejan preguntas en sus órdenes; el vendedor las ve y las responde. A Operaciones solo le importan las **no resueltas**, ordenadas por un **score de importancia** calculado al vuelo.

### Endpoint público del comprador

`POST /api/buyer/orders/{orderId}/questions` (sin autenticación). Defensas, en orden de evaluación:

1. **413** si el body supera **16 KB** (`PayloadSizeLimitFilter`, antes de cualquier parseo).
2. **429** si se superan **10 intentos por minuto por IP** (`BuyerQuestionRateLimiter`; cada intento cuenta, no solo los válidos).
3. **400** validación de texto: no vacío, máximo 2000 caracteres, sin caracteres de control salvo `\n` y `\t`. El texto se **persiste tal cual** (sin sanitización destructiva); el escape ocurre al renderizar en el frontend.
4. **404** si la orden no existe.
5. **400** si `orderItemId` no pertenece a esa orden.
6. **409** si el texto normalizado (trim + case-fold) ya está `OPEN` en esa orden.
7. **429** si la orden ya tiene **5 preguntas `OPEN`**.

Los pasos 4-7 se evalúan bajo un **lock pesimista** (`SELECT ... FOR UPDATE`) sobre la fila de la orden, así creaciones concurrentes sobre la misma orden se serializan y nunca se supera el cupo. La respuesta es mínima: solo `id`, `status` y `createdAt`, **nunca datos de la orden** (montos, comprador, productos).

```bash
# Crear una pregunta (ajustar el host según el entorno)
curl -s -X POST http://localhost:8080/api/buyer/orders/<orderId>/questions \
  -H "Content-Type: application/json" \
  -d '{"text":"¿Tienen stock en color negro?"}'
# => {"id":"<questionId>","status":"OPEN","createdAt":"..."}

# Referenciar un ítem puntual de la orden
curl -s -X POST http://localhost:8080/api/buyer/orders/<orderId>/questions \
  -H "Content-Type: application/json" \
  -d '{"orderItemId":"<orderItemId>","text":"¿Este ítem tiene garantía?"}'
```

### Endpoints del vendedor (JWT)

- `GET /api/orders/{id}/questions` — preguntas de una orden (con score, nivel y desglose).
- `GET /api/questions?unresolved=true&page=0&size=50` — cola de pendientes del vendedor, últimos 30 días, ordenada por score. Con `unresolved=false` trae el historial completo de la ventana (OPEN y RESOLVED), mismo límite de página y mismo alcance por vendedor del token.
- `POST /api/questions/{id}/answers` — responder (resuelve automáticamente; máximo una respuesta).
- `PATCH /api/questions/{id}/status` con `{"status":"RESOLVED"}` — resolver sin responder (no se puede reabrir).

### Cola y salud de Operaciones (rol OPS)

- `GET /api/ops/questions` — cola global de pendientes (todos los vendedores), últimos 30 días, ordenada por score. Solo lectura; muestra nombre del comprador, nunca email ni teléfono.
- `GET /api/ops/sellers/health` — **salud por vendedor** (Hito 7): una fila por seller con su resumen operativo de los últimos 30 días (cantidad de órdenes que facturan y revenue en ARS, preguntas abiertas, urgentes HIGH/CRITICAL, antigüedad de la más vieja sin resolver y notificaciones fallidas pendientes de reintento), más `revenueVariationPercentage` (variación 7 días actuales vs 7 días previos, mismo criterio que la variación de Métricas; `null` si el bloque anterior facturó 0). Siempre en vivo (sin cache); las agregaciones corren en la base y el flag "urgente" se calcula con el scoring. Sin datos de contacto del comprador.

### Score de importancia (0-100, con desglose)

Calculado **al vuelo** (nunca persistido, así la espera avanza con el reloj). Cada regla es un `QuestionPriorityStrategy` (Strategy); el agregador suma y expone el desglose. Empate → la más antigua primero.

| Criterio | Puntos |
|---|---|
| Espera | 1 por hora completa, tope 40 |
| Valor de la orden | 0 (<$50.000), 10 (≥$50.000), 20 (≥$200.000) |
| Palabra de reclamo ("no llegó", "reembolso", "roto", "cancelar", "reclamo") | 30 (palabra completa, insensible a mayúsculas/acentos) |
| Orden SHIPPED/DELIVERED | 10 |

Niveles: **LOW** 0-24, **MEDIUM** 25-49, **HIGH** 50-74, **CRITICAL** 75+. Toda consulta de preguntas está acotada a los últimos 30 días; una pregunta fuera de esa ventana responde `404`.

## Notificaciones (Hito 5)

Cuando una pregunta se clasifica **HIGH** o **CRITICAL**, se dispara una notificación. El evento de dominio (`QuestionEscalatedEvent`) se publica en el momento de creación de la pregunta (primera evaluación de score) y se despacha **después del commit** de la transacción (`@TransactionalEventListener(AFTER_COMMIT)`), así nunca se notifica una pregunta que termina en rollback.

- **Canales (Strategy)**: `NotificationChannel` (nombre + envío). Hoy solo `EmailLogNotificationChannel` (log). **Para agregar un canal** (Slack/SMS): crear un `@Component` que implemente `NotificationChannel` — el dispatcher lo descubre por inyección y **no hay que tocarlo**.
- **Regla exacta de idempotencia/escalación**: no se repite un aviso ya **enviado con éxito** (por pregunta+nivel+canal) ni se notifica un nivel **menor o igual** a uno ya avisado (solo escalar hacia arriba); un envío que **falló** para ese mismo nivel **sí se reintenta** (un fallo no cuenta como "ya avisado"), hasta **3 reintentos**.
- **Sin PII del comprador**: el mensaje nunca incluye nombre, email ni teléfono del comprador (solo referencias, nivel, score y el texto de la pregunta).
- **Job programado** (`@Scheduled(fixedRate = 60_000)`, cada 1 minuto): reevalúa las preguntas `OPEN` de los últimos 30 días (el score de espera cambia con el tiempo, así una pregunta puede escalar a HIGH/CRITICAL sin un evento nuevo) y reintenta los envíos fallidos.
- La entidad `Notification` persiste cada intento (pregunta, nivel, canal, estado SENT/FAILED, intentos) para garantizar la idempotencia.

## Métricas (Hito 6)

Endpoints de solo lectura (GET, sin efectos secundarios), acotados al `sellerId` del token (un token OPS recibe 403):

- `GET /api/metrics/revenue` — facturación: semana actual vs anterior (bloques de 7 días hacia atrás), variación % y serie histórica de 6 semanas. Cuenta órdenes `PAID`/`PREPARING`/`SHIPPED`/`DELIVERED` por fecha de creación. **Cacheado con Caffeine (5 min, clave = sellerId)**: la facturación tolera hasta 5 min de delay, así no se invalida por cambio de estado; la respuesta expone `calculatedAt`. Si la semana anterior es 0, `variationPercentage` es `null`.
- `GET /api/metrics/questions` — backlog de preguntas (ventana 30 días, **siempre en vivo**, sin cache): total sin resolver, urgentes (HIGH/CRITICAL, calculado con el servicio de scoring), antigüedad de la más vieja sin resolver y tiempo promedio de respuesta. Las agregaciones (conteos/promedios) corren en la base; el flag "urgente" se calcula en código.

## Vista Ops y observabilidad (Hito 7)

- **Alcance del rol OPS** (solo lectura): la cola global de preguntas sin resolver (`GET /api/ops/questions`), la salud por vendedor (`GET /api/ops/sellers/health`, ver "Cola y salud de Operaciones") y las métricas de Actuator. No puede responder ni resolver preguntas, ni cambiar estados de órdenes, ni ver métricas de vendedor (`/api/metrics/**` le devuelve 403).
- **`/actuator/metrics` restringido a Ops**: `management.endpoints.web.exposure.include=health,metrics` lo expone, y `SecurityConfig` exige rol `OPS` (`401` sin token, `403` con token `SELLER`). `/actuator/health` sigue público.
- **Salud por vendedor** (`OpsHealthService` + `OpsHealthQueryRepository`): conteos/sumas agregados en la base (una query agrupada por tabla, filtrada por ventana de 30 días y por seller); el flag "urgente" se calcula en código con el scoring. Incluye además la **columna Variación** (`revenueVariationPercentage`): facturación de los últimos 7 días vs los 7 días previos (ventana independiente de los 30 días del resto de la fila), misma fórmula que `MetricsService#revenueMetrics`; `null` si el bloque previo facturó 0. Siempre en vivo, sin cache.

## Observabilidad y resiliencia (Hito 8)

- **Correlación `X-Correlation-Id`** (`CorrelationIdFilter`): cada request recibe un id (el del header `X-Correlation-Id` si es válido — alfanumérico/puntos/guiones de 8-128 caracteres — o uno generado), lo devuelve en la respuesta y lo pone en el MDC de logging. Corre a máxima precedencia, así también lo llevan las respuestas de otros filtros (413 del límite de payload) y los 401/403 de Spring Security. **Los logs nunca incluyen parámetros ni cuerpos de request** — solo el id, método y path.
- **Logs estructurados** (`logback-spring.xml`): patrón `key=value` con `level/logger/thread/correlationId` en cada línea, pensado para grep y para no estar "a ciegas" en un incidente (picos tipo Black Friday). El layout solo referencia MDC/nivel/logger, así no puede filtrar datos de la request.
- **Métricas de aplicación**: `/actuator/metrics` (solo rol Ops, ver Hito 7) expone los Micrometer del proceso (JVM, HTTP, etc.).
- **Seed de volumen** (`VolumeDataSeeder`, `SEED_VOLUME_ENABLED=true`): 200k órdenes/2 años para un seller aparte (`VolumeSeller`), para validar paginación por cursor, índices (`orders(seller_id, created_at, status)`) y queries de métricas con datasets grandes. Idempotente (salta si ya corrió) e inserta en lotes JDBC de 5k órdenes en transacciones cortas. También crea un usuario de login `SELLER` (`volumeseller@demo.test`, misma password demo) para poder medir los endpoints autenticados contra ese dataset.
- **Limitación conocida**: el job de notificaciones (`QuestionNotificationJob`, `@Scheduled`) corre en un hilo del pool de scheduling, sin el `correlationId` de ninguna request — sus logs (reintentos y reevaluación) salen con `correlationId=none`. No hay propagación de MDC entre hilos para este job.

### Medición de performance con el dataset de volumen

Medido con el usuario `volumeseller@demo.test` (seller `VolumeSeller`, 200.000 órdenes repartidas en 730 días, ~274 órdenes/día en promedio):

- Ventana de `GET /api/orders` (30 días, todos los estados): ~8.200 órdenes elegibles para ese seller (paginadas de a 20/página).
- Ventana de `GET /api/metrics/revenue` (6 semanas = 42 días, solo estados `PAID/PREPARING/SHIPPED/DELIVERED`): 8.335 órdenes agregadas.
- `GET /api/metrics/questions` y `GET /api/questions?unresolved=true`: 0 preguntas — el seed de volumen solo genera órdenes/ítems (no preguntas), así que estos endpoints no se ejercitan bajo volumen real; su costo escala con la cantidad de preguntas `OPEN` de los últimos 30 días, no con el total de órdenes.

| Endpoint | Tiempo |
|---|---|
| `GET /api/orders` (página 1, 20/página) | ~64 ms |
| `GET /api/orders` (página 2, cursor) | ~62 ms |
| `GET /api/metrics/revenue` (1ra vez, sin cache) | ~8 ms |
| `GET /api/metrics/revenue` (2da vez, cacheada) | ~7 ms |
| `GET /api/metrics/questions` (sin preguntas) | ~16 ms |
| `GET /api/questions?unresolved=true` (sin preguntas) | ~13 ms |

Todos los tiempos están dentro de rangos aceptables; no se detectó necesidad de optimización en esta medición.

## Frontend: login y navegación (Bloque 2.1)

Primera pantalla del Bloque 2 (frontend). Login contra `POST /api/auth/tokens`, token guardado en `sessionStorage` (ver `docs/adr/0001-jwt-en-sessionstorage.md`), menú lateral y rutas condicionadas por rol.

- **Login**: tarjeta centrada, compartida por los dos roles (sin selector de rol) — título "Ingresá a tu cuenta", subtítulo "Para vendedores y equipo de operaciones."; email/contraseña; errores accesibles (`role="alert"`) para credenciales inválidas (401, mensaje genérico "Email o contraseña incorrectos."), demasiados intentos (429) y body inválido (400). El botón "Ingresar" muestra "Ingresando…" y queda deshabilitado mientras espera la respuesta.
- **Tras loguearse**: el vendedor (`SELLER`) cae en `/metrics`; Ops (`OPS`) cae en `/ops/questions`.
- **Sesión**: un `401` de cualquier request limpia el token y redirige a `/login`. Al refrescar la página con un token válido, la sesión se restaura contra `GET /api/me`.
- **Nombre de la app según rol**: la marca del menú lateral y el título de la pestaña del navegador muestran "Panel del vendedor" para `SELLER` y "Operaciones" para `OPS` (en `/login`, sin rol todavía, el título de pestaña es simplemente "Ingresar").
- **Menú por rol**: vendedor ve "Resumen" (Métricas) y "Gestión" (Órdenes, Preguntas pendientes); Ops ve "Operaciones" (Preguntas, Vendedores). Contraíble en escritorio, panel superpuesto en mobile (se cierra con click afuera, Escape, o al elegir una opción).
- **Stack nuevo**: React Router, axios, Tailwind (adelantado del Hito 3) y Testing Library + jsdom (adelantado del Hito 8) — ver tabla de stack aprobado en `AGENTS.md`.
- Estructura de carpetas (`app/`, `features/auth/`, `shared/`, `test/`) y estilo UX/UI: documentados en `AGENTS.md`, sección "Frontend: login y navegación".

## Frontend: órdenes (Bloque 2.2)

Pantallas de listado y detalle de órdenes del vendedor, sobre `features/orders/`.

- **Listado** (`/orders`): filtros por estado, comprador (nombre,email o id orden) y rango de fechas, reflejados en la URL (querystring, compartible y persiste al refrescar). Paginado por cursor contra `GET /api/orders` (20/página por defecto); "Siguiente"/"Anterior" habilitados según corresponda. Maneja carga, error (con "Reintentar") y vacío.
- **Detalle** (`/orders/:id`): datos de la orden, ítems y acciones para avanzar de estado. Cancelar y devolver piden confirmación explícita (modal) antes de ejecutar; un conflicto de concurrencia (`409`, versión desactualizada) se muestra como error accesible, invitando a recargar.
- **Datos en vivo**: `@tanstack/react-query` maneja cache/refetch; al cambiar el estado de una orden se actualiza el detalle en caché y se invalida el listado.
- **Stack nuevo**: TanStack Query (`@tanstack/react-query`) — ver tabla de stack aprobado en `AGENTS.md`.
- Estructura de carpetas (`features/orders/`) y componentes compartidos nuevos (`StatusBadge`, `ConfirmDialog`, vistas de carga/error/vacío): documentados en `AGENTS.md`, sección "Frontend: órdenes".

## Frontend: mejoras UX en listados y detalle de orden

Siete mejoras de UX/UI sobre `/orders`, `/questions`, `/ops/questions` y `/orders/:id`, implementadas de a una con verificación en desktop y 375px. Plan completo en [seller-dashboard-meli-PLAN.md](./seller-dashboard-meli-PLAN.md), sección "9. MEJORAS".

- **Skeletons en vez de spinners** (`shared/components/Skeleton.tsx`): cada pantalla con carga muestra un placeholder con la forma de su contenido final (tabla, tarjetas, detalle de orden, métricas), no un spinner genérico.
- **`totalCount` en órdenes**: `GET /api/orders` ahora también devuelve `totalCount` (todas las páginas que matchean los filtros actuales, ignorando el cursor) — cambio aditivo, no rompe el contrato previo. Habilita "Página X de Y" también en la paginación por cursor.
- **"Página X de Y"** (`shared/components/Pagination.tsx`): todo listado paginado muestra la página actual sobre el total, centrado entre los botones "Anterior"/"Siguiente" (mismo tamaño/variante `secondary`, sin texto de rango "Mostrando A–B de N"); ambos se deshabilitan en los extremos (primera/última página) para que el layout no salte. En mobile es una sola fila (`justify-between`); en desktop, igual.
- **Tamaño de página fijo en 10**: se evaluó (e implementó) un selector 10/20/50 con default 20, pero tras probarlo se decidió simplificar a un tamaño **fijo en 10**, sin selector, igual en las tres pantallas paginadas. `shared/components/Pagination.tsx` es el único componente de paginación, usado de forma idéntica por Órdenes y Preguntas (vendedor/Ops) — mismo layout y misma posición de controles en las tres.
- **Scroll al tope al cambiar de página** (`shared/useScrollToTopOnChange.ts`): paginar no deja al usuario "perdido" mirando una tabla que cambió de contenido fuera de la vista. Filtros y orden se preservan (no se resetean al paginar).
- **Spacing unificado en el detalle de orden**: una sola escala de espaciado entre secciones (cabecera, Ítems, Preguntas), reemplazando una mezcla de `mt-*`/`mb-*` inconsistente.
- **Vistas de tarjeta responsive**: `OrderTable` y `QuestionQueueTable` muestran una tabla real desde el breakpoint `md` y una lista de tarjetas por debajo (id/código, estado, fecha, comprador/total, acción principal), sin scroll horizontal forzado en mobile.

## Frontend: CSP y cierre de documentación (Bloque 2.6)

Último hito del Bloque 2: política de seguridad de contenido (CSP) y revisión final de convenciones.

- **CSP restrictiva**: inyectada dinámicamente en `index.html` por un plugin de Vite (`frontend/vite-plugin-csp.ts`), para que la misma política aplique tanto a `npm start` (dev) como al build de producción (`npm run build`, servido por Spring/Docker), sin tocar el backend.
  - `script-src 'self'` (más el hash `sha256` exacto del único script inline que Vite agrega en dev, el preámbulo de React Refresh); en producción no hay scripts inline, así que queda `'self'` sin hashes.
  - Sin `default-src` ni `style-src`: los estilos quedan sin restricción porque el dev server de Tailwind/Vite inyecta CSS vía un `<style>` creado por JS (HMR) que no se puede hashear de forma estable. Decisión y motivos completos en [docs/adr/0002-csp-sin-style-src.md](./docs/adr/0002-csp-sin-style-src.md).
  - `connect-src` cubre el backend (mismo host en 8080, o `localhost:8080`) y el websocket de HMR; `object-src 'none'`, `frame-ancestors 'none'`, `base-uri 'self'`, `form-action 'self'`.
  - Validado manualmente con `npm run build` y con el dev server de Vite: la CSP generada no bloquea el preámbulo de React Refresh ni los módulos/estilos de la app.
- **Revisión de convenciones** (sin cambios de comportamiento, solo verificación): estructura por feature (`app/`, `features/*/{api,components,hooks,pages}`, `shared/`, `test/`), reglas de import unidireccionales (`shared` no importa de `features`/`app`; una feature usa otra solo vía su `index.ts`) y diseño responsive mobile-first — todas ya se cumplían desde los hitos anteriores, no se encontraron desvíos a corregir.

## Frontend: vista Ops (Bloque 2.5)

Pantallas de solo lectura para el rol `OPS`, sobre `features/ops/`, reemplazando los placeholders de `/ops/questions` y `/ops/sellers`.

- **Cola global** (`/ops/questions`): todas las preguntas sin resolver de todos los vendedores (últimos 30 días), ordenadas por score de prioridad, paginada (50/página) contra `GET /api/ops/questions`. Muestra el nombre del comprador, nunca email ni teléfono. A diferencia de la cola del vendedor, cada fila muestra el código corto de la orden como texto (no como link), porque `/orders/:id` es una ruta exclusiva del rol `SELLER`.
- **Salud por vendedor** (`/ops/sellers`): una fila por seller contra `GET /api/ops/sellers/health` — órdenes y facturación de los últimos 30 días, preguntas abiertas/urgentes, antigüedad de la más vieja sin resolver, notificaciones fallidas y columna **Variación** (variación % de facturación, 7 días actuales vs 7 días previos, con tooltip aclarando el período — componente `Change` compartido con la tarjeta de Métricas). Siempre en vivo (sin cache), igual que el backend.
- Ambas pantallas manejan carga, error (con "Reintentar") y vacío, como el resto de la app.
- Estructura de carpetas (`features/ops/`) y detalle de reutilización entre features: documentados en `AGENTS.md`, sección "Frontend: vista Ops".

## Arquitectura y convenciones (backend)

Paquetes por capa bajo `com.hackerrank.challenge`: `controller`, `service`, `repository`, `dto`, `mapper` (estos dos últimos se pueblan desde el Hito 2/3), más `domain` (entidades JPA), `service/scoring` (estrategias de prioridad), `service/notification` (canales, dispatcher, evento y job) y `config`.

- Services: clases concretas; interfaces solo donde hay variación real (ej. canales de notificación).
- Inyección exclusivamente por constructor (sin `@Autowired` en campos).
- DTOs como `record` con Bean Validation; las entidades JPA nunca se exponen en la API.
- MapStruct para mapeo entidad↔DTO con `unmappedTargetPolicy = ERROR` (falla la compilación si falta un campo); DTOs que combinan múltiples fuentes calculadas en runtime (`QuestionResponse`, `SellerHealthResponse`) se arman a mano a propósito (ver `AGENTS.md`).
- Lombok limitado a `@Getter` y constructores; prohibido `@Data`.
- Errores de API como `ProblemDetail` (RFC 7807) con manejo centralizado en `GlobalExceptionHandler`.
- Controllers nunca acceden a repositorios directamente: siempre delegan en un service (ej. `MeController` → `UserService`).

## Auditoría de backend

Se realizó una auditoría completa de `backend/` (ver [docs/backend-audit-report.md](./docs/backend-audit-report.md)). De los hallazgos reportados, se corrigieron 3 (bug en `unresolved=false` de la cola de preguntas, deduplicación de lógica en `NotificationService`, y extracción de `UserService` para que `MeController` no acceda a repositorios directamente) y se documentó una decisión de no migrar cierto mapeo manual a MapStruct; el resto queda pendiente de aprobación. Detalle en `AGENTS.md`, sección "Auditoría de backend".


## Escalabilidad

Cómo escalaría este proyecto a volumen de Mercado Libre: cuellos de botella actuales, caché con Redis, mensajería con Kafka y roadmap por fases. Ver [docs/SCALING.md](./docs/SCALING.md).
