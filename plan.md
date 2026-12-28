# Plan: Seller Dashboard (Órdenes, Preguntas, Notificaciones, Métricas)

## Requisitos Funcionales

**Órdenes (Objetivo #1)**
- Catálogo de productos por vendedor.
- Tabla `buyers`: un comprador pertenece a un único vendedor (no hay compradores compartidos entre vendedores).
- Orden con 1+ ítems (producto, cantidad, precio unitario al momento de compra), referencia a un `buyer`, estado, fecha. Moneda ARS, zona horaria `America/Argentina/Buenos_Aires`.
- Convención de modelo de datos: toda tabla de negocio (buyers, products, orders, order_items, questions, notifications) lleva `seller_id`; las claves foráneas entre ellas usan `seller_id` como parte de la clave (claves compuestas), de modo que sea imposible a nivel de esquema referenciar una fila de otro vendedor (ej. un `order_item` no puede apuntar a un `product` de otro seller).
- Ciclo de vida de orden: `CREATED → PAID → PREPARING → SHIPPED → DELIVERED`; `CANCELLED` solo permitido antes de `SHIPPED`; `RETURNED` solo permitido después de `DELIVERED`.
- Endpoint para que el vendedor cambie el estado de una orden, validando transición permitida; control de concurrencia optimista (ej. columna `version`) — un cambio simultáneo sobre la misma orden responde 409.
- Listado `GET /api/orders`: por defecto últimos 30 días, paginado por cursor (20 por página, máximo 100 por página), filtros por estado, rango de fechas y comprador.
- Dataset seed con escenarios realistas (múltiples productos/órdenes/estados), con fechas relativas a "hoy" (ver sección Datos).
- Aislamiento estricto por vendedor: un vendedor nunca ve datos de otro.

**Preguntas de compradores (Objetivo #2)**
- Endpoint público bajo `/api/buyer/**` (sin login, sin pantalla propia) para que el comprador cree preguntas; documentado con ejemplos `curl` en el README.
  - Validaciones de entrada: `Content-Length` máximo 16 KB → 413 si se excede.
  - Rate limit: 10 intentos por minuto por IP → 429.
  - Máximo 5 preguntas `OPEN` simultáneas por orden → 429 si se supera.
  - Si el texto es idéntico (normalizado) a una pregunta ya `OPEN` en esa orden → 409 (este chequeo de duplicado se evalúa antes que el límite de 5 abiertas).
  - Concurrencia: dentro de la transacción, la fila de la orden se bloquea con lock pesimista (`SELECT ... FOR UPDATE`) antes de validar duplicado (409) y máximo de abiertas (429), en ese orden. Así, dos creaciones simultáneas sobre la misma orden se serializan y ninguna puede colarse superando los límites.
  - La respuesta del endpoint nunca incluye datos de la orden (ni montos, ni comprador, ni productos) — solo confirmación de creación (ej. id de la pregunta y estado).
- Texto de la pregunta: no vacío, máximo 2000 caracteres, sin caracteres de control salvo `\n` y `\t`. Se persiste tal cual (sin modificar ni truncar); el escape ocurre únicamente al renderizar en el frontend (nunca `dangerouslySetInnerHTML`).
- Pregunta ligada a una orden, referencia opcional a un **ítem de la orden** (`order_item_id`); FK `(order_item_id, order_id)` → la base rechaza un ítem de otra orden.
- Ciclo de vida: `OPEN → RESOLVED`. Se resuelve al responder, o puede marcarse resuelta manualmente sin responder. Máximo una respuesta por pregunta.
- Toda consulta de preguntas (vendedor u Ops) está acotada a los últimos 30 días; una pregunta fuera de esa ventana responde 404 al consultarla por id.
- A Operaciones solo le importan las no resueltas, ordenadas por score de importancia (0-100, desglosado):
  - Espera: 1 punto/hora completa, tope 40.
  - Valor de orden: 0 (<50.000 ARS), 10 (≥50.000), 20 (≥200.000).
  - Palabras de reclamo ("no llegó", "reembolso", "roto", "cancelar", "reclamo"): 30 pts, palabra completa, case/acento-insensitive.
  - Estado de orden SHIPPED/DELIVERED: 10 pts.
  - Niveles: LOW 0-24, MEDIUM 25-49, HIGH 50-74, CRITICAL 75+. Empate → más antigua primero.
  - Cálculo on-the-fly (no persistido), expuesto con su desglose.

**Notificaciones (Objetivo #3)**
- Al clasificar una pregunta como HIGH o CRITICAL, disparar notificación. Evento publicado en el momento de creación de la pregunta (evaluación inicial de score).
- Interfaz `NotificationChannel` (nombre + envío); canal activo seleccionable por configuración (hoy solo email/log).
- Despacho vía evento de Spring (`ApplicationEventPublisher`) después del commit de la transacción (`TransactionalEventListener(AFTER_COMMIT)`).
- No se repite un aviso ya enviado con éxito (idempotencia por pregunta+nivel+canal) ni se notifica un nivel menor o igual a uno ya avisado para esa pregunta (solo escalar hacia arriba: ej. si ya se avisó HIGH, un recálculo que dé MEDIUM no notifica, pero uno que dé CRITICAL sí). Un envío que falló para ese mismo nivel sí se reintenta (no cuenta como "ya avisado").
- El mensaje de la notificación no incluye datos del comprador (sin PII).
- Hasta 3 reintentos por notificación fallida.
- Job programado cada 1 minuto que reevalúa preguntas `OPEN` de los últimos 30 días (el score de espera cambia con el tiempo) y reintenta envíos fallidos.
- Test que agrega un canal de prueba (`FakeNotificationChannel`) para probar extensibilidad sin tocar el despachador.

**Métricas (Objetivo #4)**
- Facturación: semana actual vs anterior (bloques de 7 días hacia atrás) + variación % + serie histórica de 6 semanas. Cuenta órdenes PAID/PREPARING/SHIPPED/DELIVERED por fecha de creación. Cache Caffeine 5 min, keyed por sellerId (del token), sin invalidación por cambio de estado; se expone timestamp de cálculo; si semana anterior es 0, variación vacía/null.
- Preguntas (ventana 30 días, sin cache, siempre en vivo): total sin resolver, urgentes (HIGH/CRITICAL), antigüedad de la más vieja sin resolver, tiempo promedio de respuesta.
- Agregaciones (sumas/conteos/promedios) resueltas en la base de datos; cálculo de "urgentes" resuelto en código (requiere el scoring).
- Frontend: cards de métricas + gráfico de línea (Recharts) con eje Y desde cero.

**Autenticación / Autorización**
- Tabla `app_users` separada del dominio de negocio (no es `sellers` ni `buyers`): credenciales de login con email + password (BCrypt), rol `SELLER` u `OPS`. `seller_id` es obligatorio cuando el rol es `SELLER` y debe ser nulo cuando el rol es `OPS` (constraint a nivel de esquema).
- JWT firmado con expiración de 1 hora, validado vía Spring Security `oauth2-resource-server` (JWT local, no IdP externo). Algoritmo HS256.
- `sellerId` se extrae exclusivamente del token; ningún endpoint acepta sellerId por parámetro/body.
- Acceso a recurso de otro vendedor → 404 (no 403, para no filtrar existencia).
- Rate limiting de login: máximo 5 intentos fallidos cada 15 minutos, combinando email + IP como clave.
- Rol `OPS` separado, solo lectura: cola global de preguntas sin resolver (sin datos de contacto del comprador) + vista de salud con una fila por vendedor.
- Tests de acceso cruzado entre vendedores (seller A no puede ver recursos de seller B).
- CORS: permitir métodos GET, POST y PATCH, y el header `Authorization`; configurado vía un bean `CorsConfigurationSource` explícito (no solo `@CrossOrigin`) para que las reglas también se apliquen a las respuestas 401/403 que genera Spring Security (que de otro modo no llevan headers CORS y rompen la lectura del error en el navegador).

## Requisitos No Funcionales
- Escalabilidad ante picos ~10x (Black Friday/Navidad): diseño que no requiera reescritura total; observabilidad (logs estructurados, métricas de aplicación) para no estar "a ciegas" en un incidente.
- Rendimiento con historial grande (cientos de miles de órdenes por vendedor): queries acotadas por ventana de tiempo (30 días para preguntas), paginación en listados, índices en columnas de filtro (sellerId, status, createdAt, buyerId).
- Seguridad de datos: aislamiento estricto multi-tenant, validación de input de compradores al guardar y escape al mostrar, JWT con expiración, passwords hasheadas.
- Consistencia de "en vivo" vs "cacheable": backlog de preguntas sin resolver debe reflejar cambios inmediatamente (sin cache); métricas de facturación toleran hasta 5 min de delay.
- Extensibilidad: nuevos canales de notificación y nuevas reglas de scoring deben poder agregarse sin modificar el despachador/orquestador central (Strategy pattern).
- Persistencia con relaciones reales entre entidades (FKs), aunque sea embebida (H2 en memoria + Flyway, ya presente en el repo).
- Documentación (README) que permita a ingenieros nuevos + sus asistentes de IA entender convenciones rápido: estructura de carpetas, decisiones de diseño, cómo correr todo.
- Cumplir instrucciones de entorno: backend puerto 8080, frontend puerto 3000, host 0.0.0.0, CORS ya preparado para dominios `*-3000.hrcdn.net`.

## Assumptions (decisiones ya tomadas por el usuario)
- Auth: login real JWT (HS256, 1h de expiración, no OAuth externo), sellerId derivado 100% del token. Clave de firma en `APP_JWT_SECRET`; si falta, se genera una al arrancar (válido para demo, no persiste entre reinicios). Usuarios demo con contraseña `demo1234`, configurable por variable de entorno.
- Usuarios de login: tabla `app_users` separada de `sellers`/`buyers`, con rol `SELLER` (seller_id obligatorio) u `OPS` (seller_id nulo).
- Notificaciones: solo canal email/log por ahora; diseño Strategy + evento post-commit para que sumar Slack/SMS sea solo agregar una clase. No se repiten avisos exitosos ni se baja de nivel; un fallo del mismo nivel sí se reintenta.
- Scoring de prioridad: fórmula fija definida arriba (espera, valor de orden, keywords de reclamo, estado), recalculada al consultar y al reevaluar en el job.
- Métricas: Caffeine cache 5 min solo para facturación; preguntas siempre en vivo; rol OPS de solo lectura sin PII de compradores.
- Multi-tenancy a nivel de esquema: toda tabla de negocio lleva `seller_id`; relaciones entre tablas de negocio usan claves compuestas que incluyen `seller_id`, para que sea imposible mezclar datos de vendedores distintos aunque el código tenga un bug.
- IDs: UUID en toda entidad de negocio.
- CORS: GET/POST/PATCH + header `Authorization`, vía `CorsConfigurationSource` explícito que también cubre las respuestas 401/403 de Spring Security.
- Colas de preguntas (vendedor/Ops): tamaño de página 50 por defecto, máximo 100; muestran nombre del comprador, nunca email ni teléfono.
- Observabilidad: `/actuator/health` público, `/actuator/metrics` solo rol Ops; todo request/respuesta lleva `X-Correlation-Id` (se genera si no viene) propagado a logs, sin loguear parámetros ni cuerpos de request.
- Seed: dataset de demo chico activo por defecto (3 sellers + 1 Ops); seed de volumen (200.000 órdenes en 2 años, para probar performance) existe pero está apagado por defecto, activable por configuración.
- Swagger/OpenAPI público (sin auth) pero apagable por variable de entorno.
- `backend/.env` y `frontend/.env` existen como plantillas de configuración local, sin secretos reales.
- Arquitectura en capas (controller → service → repository), DTOs como records mapeados con MapStruct, servicios como clases concretas (interfaces solo cuando aportan diseño real, ej. `NotificationChannel` o estrategias de scoring), inyección por constructor, validación con Bean Validation en DTOs, errores como `ProblemDetail`. Detalle completo en la sección "Arquitectura y Convenciones" y en `AGENTS.md`.
- Stack: se mantiene lo ya scaffoldeado (Spring Boot 3.2.5 + JPA + Flyway + React/Vite/TS). Dependencias nuevas aprobadas, cada una se agrega recién en el hito que la necesita (ver Detailed Changes), no todas desde el Hito 0:
  - Backend: `spring-boot-starter-actuator` (Hito 0), `spring-boot-starter-validation` + Lombok + MapStruct (Hito 1), `spring-boot-starter-security` + `spring-boot-starter-oauth2-resource-server` + `springdoc-openapi` 2.x (Hito 2, adelantado para poder probar la API sin frontend), Caffeine (Hito 6).
  - Frontend (todas se agregan en el Bloque 2, en el hito que corresponda): React Router + axios + Testing Library/jsdom + Tailwind (Bloque 2.1, login — primera pantalla, Tailwind adelantado del Hito 3 porque el estilo UX/UI ya definido para esa pantalla depende de sus clases), TanStack Query (Bloque 2.2), Recharts (Bloque 2.4). Vitest ya está scaffoldeado.
  - No se agregan dependencias fuera de esta lista sin aprobación explícita (documentado en AGENTS.md).
- Datos: H2 **en memoria** (no file-based) en modo PostgreSQL, esquema versionado con Flyway; seed cargado por una clase Java (`CommandLineRunner`/`@Component` de seed) con fechas relativas a "hoy" (no hardcodeadas), para que el dataset de demo nunca quede "viejo". Seed incluye 3 vendedores + 1 usuario Ops.
- Frontend: token JWT en `sessionStorage` (no cookies); un 401 redirige al login. Decisión documentada en un ADR explicando el porqué (trade-off simplicidad/XSS vs CSRF). Tras loguearse, el vendedor entra a Métricas (mientras esa pantalla no exista, entra a Órdenes) y Ops entra a su cola; páginas separadas con menú según rol. Filtros de órdenes reflejados en la URL (querystring); detalle de orden en `/orders/:id` con acción de cambio de estado; cancelar y devolver piden confirmación explícita. Preguntas se responden desde el detalle de la orden, mostrando nivel, puntaje y desglose. Refetch de datos en vivo al responder una pregunta y al volver a la pestaña (focus/visibility, vía TanStack Query). CSP restrictiva para scripts, agregada solo si se valida que no rompe el dev server ni el build.
- Arquitectura y estilo del frontend (aplica desde el Bloque 2.1, ver sección "0. Arquitectura y Estilo del Frontend"): organización por feature (`app/`, `features/<nombre>/{api,components,hooks,pages}`, `shared/`, `test/`) con reglas de import unidireccionales (`shared` no importa de `features`/`app`; una feature usa otra solo vía su `index.ts`); UI sobria de panel de gestión solo con Tailwind (sin librería de componentes/íconos); mobile-first de 360px a escritorio con menú lateral contraíble en escritorio y overlay en mobile.
- Documentación viva: `README.md` y `AGENTS.md` (raíz del proyecto) se actualizan en cada hito, no solo al final. `AGENTS.md` es una guía corta en español para agentes/ingenieros nuevos: qué documentos leer, mapa de carpetas, stack aprobado (no sumar dependencias sin OK), comandos, configuración, modelo de datos, reglas de seguridad (aislamiento por vendedor, texto de comprador no confiable), patrones existentes y cómo extenderlos (nuevo canal de notificación, nueva regla de scoring), convenciones de capas/DTO/mapper, y qué convenciones no romper. Describe solo lo que ya existe en cada momento (se amplía hito a hito).

## Arquitectura y Convenciones (backend)
- Paquetes por capa: `controller` (HTTP, `@Valid` sobre DTOs), `service` (reglas de negocio y `@Transactional`), `repository` (Spring Data), `dto` (records de entrada/salida), `mapper` (interfaces MapStruct).
- Services son clases concretas; se evita el patrón `Service`/`ServiceImpl` por costumbre. Una interfaz se justifica solo cuando hay variación real de comportamiento (ej. `NotificationChannel`, estrategias de scoring de prioridad).
- Inyección de dependencias exclusivamente por constructor; prohibido `@Autowired` en campos.
- Validación de entrada con Bean Validation (`@Valid` + anotaciones en DTOs): tipos correctos, longitudes mínimas/máximas explícitas, y todo `@Pattern` de formato anclado con `^` y `$`. Las reglas de negocio (transiciones de estado, scoring, límites de preguntas, etc.) viven en el service, no en el DTO ni en el controller.
- Mapeo entidad↔DTO con MapStruct; mapper configurado para que un campo sin mapear falle la compilación (`unmappedTargetPolicy = ERROR` o equivalente). Las entidades JPA nunca se exponen directamente en la API.
- Lombok limitado a getters y constructores (`@Getter`, `@AllArgsConstructor`/`@RequiredArgsConstructor`); prohibido `@Data`.
- Errores de API devueltos como `ProblemDetail` (RFC 7807), con manejo centralizado (`@RestControllerAdvice`).
- Convención de URLs y códigos HTTP (aplica a todos los hitos):
  - URLs sin verbos: recursos y sub-recursos (ej. `PATCH /api/orders/{id}/status`, `PATCH /api/questions/{id}/status`, `POST /api/auth/tokens`), nunca `POST /api/auth/login` ni `POST /api/questions/{id}/resolve`.
  - 400: entrada inválida o mal formada (incluye referenciar un ítem que no pertenece a la orden).
  - 401: request sin token válido.
  - 403: rol autenticado pero no permitido para el recurso.
  - 404: recurso inexistente o perteneciente a otro vendedor.
  - 409: transición de estado no permitida o conflicto de versión/concurrencia.
  - 413: cuerpo de request demasiado grande.
  - 429: límites de tasa o de cupo excedidos.
  - Ningún endpoint `GET` modifica estado ni tiene efectos secundarios persistentes.
  - Swagger/OpenAPI documenta, para cada endpoint, los códigos de error posibles con su motivo (no solo el 200 feliz).

## Orden de trabajo

- **Bloque 1 — Backend y base de datos**: parte backend de los Hitos 1 a 8, en ese orden. No se toca `frontend/src` salvo pedido explícito.
- **Bloque 2 — Frontend** (recién cuando el Bloque 1 esté terminado y aprobado): todo lo de frontend de esos hitos, en este orden:
  1. Login, token en `sessionStorage`, menú según rol y el ADR (frontend del Hito 2).
  2. Órdenes: listado, filtros y detalle con cambio de estado (frontend del Hito 3).
  3. Preguntas: en el detalle de la orden y pantalla de pendientes del vendedor con enlace a la orden (frontend del Hito 4).
  4. Métricas: cards y gráfico (frontend del Hito 6).
  5. Vista Ops (frontend del Hito 7).
  6. CSP y cierre de documentación (frontend del Hito 8).
- Hito 0 ya está hecho (full-stack, incluye su parte de frontend) y no se reabre.
- Las dependencias de frontend se agregan recién en el Bloque 2, en el hito que corresponda (ver "Stack" en Assumptions). Testing Library y jsdom entran con la primera pantalla de frontend (login, Hito 2), no al final.
- Swagger (`springdoc-openapi`) se adelanta al Hito 2 (backend): rutas públicas en Security, apagable por variable de entorno; permite probar la API sin frontend. No se suma al CORS explícito (uso directo navegador/curl).
- Cada hito (backend o frontend) termina con la app arrancando (`npm start`) y los tests en verde (`npm test`).

## Detailed Changes

### Hito 0 — Esqueleto que arranca (prioridad inmediata) — HECHO
- `backend/build.gradle`
  - Agregar `spring-boot-starter-actuator` (única dependencia nueva de este hito).
- `backend/src/main/java/com/hackerrank/challenge/config/CorsConfig.java` (reemplaza al `WebMvcConfigurer` actual)
  - Definir bean `CorsConfigurationSource` acotado al origen del frontend (patrones ya definidos en `application.properties`: `https://*-3000.hrcdn.net` y `http://localhost:3000`).
  - Registrar además un bean `CorsFilter` (de Spring, orden alto) que use ese `CorsConfigurationSource`: como en este hito todavía no está Spring Security, el `CorsConfigurationSource` solo no se aplica; el `CorsFilter` garantiza que CORS cubra también `/actuator/health` (fuera del alcance del mapping MVC).
- `backend/src/main/resources/application.properties`
  - Exponer `/actuator/health` público (`management.endpoints.web.exposure.include=health`).
- `frontend/vite.config.ts`
  - Ya configurado: `server.host = '0.0.0.0'`, `server.port = 3000`, `server.strictPort = true`, `server.allowedHosts = true` — solo verificar.
- `frontend/src/App.tsx`
  - Pantalla inicial simple que llama a `/actuator/health` (usando el `baseURL` ya existente en `frontend/src/config/api.ts`) y muestra "backend conectado"; mientras Spring no respondió, reintenta con polling/backoff corto en vez de mostrar error.
- `frontend/package.json`
  - Confirmar que `npm install` instala ambos lados, que `npm start` (concurrently) levanta backend (gradle bootRun) y frontend (vite) juntos, y que `npm test` corre un test de cada lado (Vitest en frontend, JUnit en backend) — ya scaffoldeado, solo validar que sigue funcionando.
- `README.md` (raíz)
  - Crear versión inicial: qué es el proyecto, cómo instalar/levantar/testear, puertos.
- `AGENTS.md` (raíz, ya existe — no borrar secciones)
  - Completar versión inicial: estructura de carpetas actual, cómo correr el proyecto, y aviso de que se amplía en cada hito.
  - Incluir la sección "Stack aprobado" completa (backend + frontend, marcando por ítem ✅ instalado / ⏳ aprobado pendiente, con nota de lista cerrada y notas de versiones: Caffeine con starter-cache + caffeine sin versión manual, números de versión a confirmar contra el registro al instalar). Si la sección ya existe, no borrarla: actualizar el estado instalado/pendiente.
- Validación final (criterio de cierre del hito): correr `npm install`, `npm test` y `npm start` desde `frontend/`, mostrar el resultado al usuario y esperar su OK antes de avanzar.
- Pendiente manual (`.gitignore` es read-only en este entorno): agregar `data/` y `backend/.env` a `.gitignore`, mismo criterio ya documentado en `setup-stack-seller-dashboard-PLAN.md`.

### Hito 0.1 — Empaquetado, higiene de repo y checklist de cierre (prioridad, antes del Hito 1)
- `.gitignore` (pendiente manual, archivo read-only en este entorno: documentar el contenido requerido para que el usuario lo aplique): confirmar exclusión de `build/`, `target/`, `dist/`, `*.class`, `node_modules/`; revisar el árbol del repo y remover del control de versiones cualquier compilado ya trackeado.
- `.dockerignore` (raíz, nuevo): mismas exclusiones que `.gitignore` (`build/`, `target/`, `dist/`, `*.class`, `node_modules/`) para no inflar el contexto de build de Docker.
- `Dockerfile` (raíz, nuevo, multi-stage, sin dependencias nuevas de build):
  - Stage 1 (Node): instala dependencias de `frontend/` y compila (`npm run build`) a estáticos.
  - Stage 2 (Java 17): compila el backend (Gradle), copia los estáticos del stage 1 al classpath de Spring (`src/main/resources/static` o equivalente) para que Spring los sirva, y expone solo el puerto 8080.
  - No reemplaza a H2 (sigue en memoria, sin base externa) ni agrega Docker Compose; no cambia el flujo de `npm start` en desarrollo (ese sigue siendo frontend:3000 + backend:8080 por separado).
  - Preparado para cuando exista React Router (Bloque 2): Spring debe servir `index.html` como fallback ante rutas internas no reconocidas (ej. `/orders/123` recargado directo), y Security debe dejar públicos los recursos estáticos del frontend compilado.
- `README.md`:
  - Sección de arranque en un solo comando: `npm install && npm start` desde `frontend/`.
  - Sección de comandos Docker: build y run de la imagen multi-stage, puerto expuesto 8080.
  - Nueva sección "Uso de IA" con dos casos reales (no inventados, a confirmar con el usuario antes de redactar en forma final):
    1. Un caso donde se modificó o rechazó una sugerencia/output de la IA, y el motivo.
    2. Un caso donde la IA detectó algo que se le había pasado al usuario.
- `AGENTS.md`: agregar la sección "Checklist de cierre de hito" (ver bloque reutilizable más abajo), aplicable a todo hito siguiente (backend y frontend).
- Revisar `backend/build.gradle` y `frontend/package.json`: identificar y remover cualquier dependencia declarada que no se use.
- Validación final del hito: build de la imagen Docker exitoso, contenedor sirviendo frontend+backend en el puerto 8080, `npm start` sigue funcionando igual que antes, `.gitignore`/`.dockerignore` sin compilados versionados, docs actualizadas.

**Checklist de cierre de hito (reutilizable, a partir de este hito)** — se repite al final de cada hito del Bloque 1 y del Bloque 2:
- Los tests cubren errores y casos límite, no solo el camino feliz; se rompe a propósito una regla de negocio, se muestra el test fallando, y se restaura.
- Ningún endpoint `GET` modifica la base de datos.
- URLs sin verbos y códigos HTTP correctos (400/401/403/404/409/413/429 según corresponda).
- Sin dependencias declaradas sin usar ni archivos compilados versionados.
- `Dockerfile`, `README.md` y Swagger (desde que exista, Hito 2 en adelante) al día.

### Hito 1 — Esquema, entidades y seed de dominio
- `backend/src/main/resources/application.properties`
  - Cambiar a H2 **en memoria** (`jdbc:h2:mem:challenge;MODE=PostgreSQL`), con Flyway habilitado.
- `backend/build.gradle`
  - Agregar dependencias que usa este hito: `spring-boot-starter-validation`, Lombok, MapStruct 1.5.5 + `lombok-mapstruct-binding`.
- `backend/src/main/resources/db/migration/`
  - Primera migración Flyway (`V1__init_schema.sql`): tablas de dominio `sellers`, `buyers`, `products`, `orders`, `order_items`, `questions`, `notifications`. Toda tabla de negocio con `seller_id`; relaciones entre ellas con claves compuestas que incluyen `seller_id`. Columna `version` en `orders` para locking optimista. IDs UUID.
- `backend/src/main/java/com/hackerrank/challenge/`
  - Estructura de paquetes por capa: `controller`, `service`, `repository`, `dto`, `mapper`.
  - Entidades JPA de dominio (Seller, Buyer, Product, Order, OrderItem, Question) y repositorios Spring Data.
  - Clase de seed en Java (ej. `DevDataSeeder implements CommandLineRunner`) con fechas relativas a `LocalDate.now()`/`Instant.now()`: 3 vendedores + datos mínimos de catálogo/buyers/órdenes para validar que el esquema sirve datos reales. Seed de volumen (200.000 órdenes/2 años) como clase aparte, apagada por defecto vía configuración.
  - Manejo centralizado de errores con `ProblemDetail` (`@RestControllerAdvice`).
- Actualizar `README.md` y `AGENTS.md`: modelo de datos de dominio, convención de claves compuestas con seller_id, convenciones de capas/DTO/mapper/Lombok/errores (sección "Arquitectura y Convenciones").

### Hito 2 — Login (backend) + Swagger y aislamiento multi-vendedor
- `backend/build.gradle`
  - Agregar dependencias que usa este hito: `spring-boot-starter-security`, `spring-boot-starter-oauth2-resource-server` y `springdoc-openapi` 2.x (Swagger, adelantado de Hito 8 para probar la API sin frontend, sus rutas `/swagger-ui/**` y `/v3/api-docs/**` quedan públicas en Security y se pueden apagar por variable de entorno `SWAGGER_ENABLED`).
- `backend/.env` (plantilla, sin secretos).
- Migración Flyway adicional: tabla `app_users` (password hasheada con BCrypt, rol `SELLER`/`OPS`, `seller_id` nullable con constraint: obligatorio si SELLER, nulo si OPS). Seed Java ampliado para incluir 1 usuario Ops y credenciales demo (contraseña `demo1234`, configurable) para los 3 sellers del Hito 1.
- `AuthController` (DTOs de login/respuesta validados con Bean Validation: email con formato anclado `^...$`, password con longitud mínima/máxima): `POST /api/auth/tokens` (email+password → JWT HS256 de 1h, firmado con `APP_JWT_SECRET` o clave generada al arrancar), rate limit de 5 intentos fallidos cada 15 min por combinación email+IP (429 si se supera el límite, 401 si las credenciales son inválidas, bloqueo temporal en memoria).
- Configuración Spring Security: filtro JWT, extracción de `sellerId`/`role` desde claims, reglas de autorización por rol (`SELLER`, `OPS`); el `CorsConfigurationSource` del Hito 0 se aplica explícitamente también a las respuestas 401/403 generadas por los `AuthenticationEntryPoint`/`AccessDeniedHandler` de Security (para que el navegador pueda leer el error), y se amplía a header `Authorization` y métodos GET/POST/PATCH.
- Convención: todo repositorio/consulta de datos de seller se filtra por `sellerId` del `SecurityContext`; recurso ajeno → 404.
- `docs/adr/` (o similar): ADR sobre token JWT en `sessionStorage` vs cookies (trade-offs, por qué se eligió sessionStorage).
- Tests de integración: login válido/inválido, bloqueo tras 5 intentos, expiración de token, acceso cruzado entre sellers (A no ve recursos de B), y que un 401/403 trae headers CORS correctos.
- Actualizar `README.md` y `AGENTS.md`: cómo loguearse, cómo se deriva el sellerId, reglas de seguridad vigentes, modelo `app_users` vs `sellers`/`buyers`.

### Hito 3 — Catálogo y órdenes (backend)
- Entidades `Buyer`, `Product`, `Order`, `OrderItem` ya creadas en el Hito 1; en este hito se agrega la máquina de estados de órdenes: `CREATED → PAID → PREPARING → SHIPPED → DELIVERED`; `CANCELLED` solo antes de `SHIPPED`; `RETURNED` solo después de `DELIVERED`. Validación de transición en el service, rechazando transiciones inválidas.
- DTOs (records) y mappers MapStruct para `Order`/`OrderItem`/`Product`; entidades nunca expuestas en la API.
- Endpoint `PATCH /api/orders/{id}/status` (vendedor cambia estado) con control de concurrencia optimista vía columna `version`; conflicto de escritura simultánea → 409.
- Endpoints: `GET /api/orders` (ventana default 30 días, paginado por cursor: 20/página por defecto, máximo 100; filtros status/buyer/rango de fechas), `GET /api/orders/{id}`.
- Montos en ARS; fechas/horas formateadas en zona `America/Argentina/Buenos_Aires`.
- Ampliar seed Java del Hito 1 con dataset más realista (más buyers/productos/órdenes/estados variados, fechas relativas a hoy).
- Índices en `orders(seller_id, created_at, status)` y `orders(seller_id, buyer_id)` (clave compuesta con seller_id).
- Actualizar `README.md` y `AGENTS.md`: máquina de estados, convención de paginado/cursor.

### Hito 4 — Preguntas de compradores + scoring de prioridad (backend)
- Entidad `Question` (orderId, orderItemId opcional — ítem de la orden, texto, estado OPEN/RESOLVED, timestamps, respuesta única).
- Validación de texto: no vacío, máximo 2000 caracteres, sin caracteres de control salvo `\n`/`\t` (rechazo en creación, no sanitización destructiva). Persistencia tal cual.
- Endpoint público `POST /api/buyer/orders/{id}/questions` (sin auth):
  - 413 si el body supera 16 KB.
  - 429 si se superan 10 intentos/minuto por IP.
  - Dentro de la transacción: `SELECT ... FOR UPDATE` sobre la fila de la orden (lock pesimista) antes de evaluar duplicado y cupo, para serializar creaciones concurrentes sobre la misma orden.
  - 409 si el texto normalizado coincide con una pregunta `OPEN` existente en esa orden (se chequea primero, ya con el lock tomado).
  - 429 si ya hay 5 preguntas `OPEN` en esa orden (se chequea después del 409, con el mismo lock).
  - Respuesta mínima, sin datos de la orden (solo confirmación + id).
  - Documentado con ejemplos `curl` en el README.
- Servicio de scoring con Strategy (una clase por criterio: espera, valor de orden, keywords, estado de orden) + agregador que arma score 0-100 y nivel.
- Endpoints vendedor/Ops: `GET /api/orders/{id}/questions`, `POST /api/questions/{id}/answer` (responder resuelve automáticamente; ítem referenciado que no pertenece a la orden → 400), `PATCH /api/questions/{id}/status` (resolver sin responder, body `{"status":"RESOLVED"}`), `GET /api/questions?unresolved=true` (ordenado por score, ventana 30 días, paginado: 50 por página por defecto, máximo 100). Consulta de pregunta fuera de la ventana de 30 días → 404. Listados muestran nombre del comprador, nunca email ni teléfono.
- Tests unitarios de cada regla de scoring y del agregador (empates, topes, insensibilidad a acentos/mayúsculas); tests de los códigos 413/429/409 del endpoint público.
- Test de concurrencia: disparar N creaciones simultáneas (ej. 10 hilos/requests paralelas) sobre la misma orden vacía de preguntas y verificar que exactamente 5 se crean como `OPEN` y el resto responde 429, sin superar nunca el límite (valida que el lock pesimista serializa correctamente).
- Actualizar `README.md` (sección curl del endpoint público) y `AGENTS.md` (reglas de validación de texto, ciclo de vida de preguntas, cómo agregar una regla de scoring, y la convención de lock pesimista en creación de preguntas).

### Hito 5 — Notificaciones extensibles (backend)
- Interfaz `NotificationChannel` + implementación `EmailLogNotificationChannel`.
- Evento de dominio `QuestionEscalatedEvent` publicado en el momento de creación de la pregunta (primera evaluación de score); listener `@TransactionalEventListener(phase = AFTER_COMMIT)`.
- Registro de notificaciones enviadas, con regla exacta: no se repite un aviso ya enviado **con éxito** (idempotencia por pregunta+nivel+canal) ni se avisa un nivel menor al ya avisado para esa pregunta (solo escalar hacia arriba); un envío que **falló** para ese mismo nivel sí se reintenta (un fallo no cuenta como "ya avisado"). Mensaje sin datos del comprador; hasta 3 reintentos por notificación fallida.
- Job `@Scheduled(fixedRate = 60_000)` (cada 1 minuto) que reevalúa preguntas `OPEN` de últimos 30 días y reintenta notificaciones fallidas.
- Test de extensibilidad: `FakeNotificationChannel` registrado dinámicamente, sin tocar el despachador. Test específico de la regla de reintento: un fallo en nivel HIGH se reintenta y, al tener éxito, no se reenvía; un recálculo que baje a MEDIUM no genera notificación.
- Actualizar `README.md` y `AGENTS.md`: cómo agregar un canal nuevo (Slack/SMS) sin tocar el despachador.

### Hito 6 — Métricas (backend)
- `backend/build.gradle`: agregar `caffeine`.
- Endpoint `GET /api/metrics/revenue` (semana actual vs anterior, variación %, serie 6 semanas), cacheado con Caffeine (5 min, key = sellerId), timestamp de cálculo incluido en la respuesta.
- Endpoint `GET /api/metrics/questions` (sin resolver, urgentes, antigüedad máxima, tiempo promedio de respuesta), sin cache, ventana 30 días.
- Queries de agregación (SUM/COUNT/AVG) en JPQL/SQL; cálculo de "urgentes" en código reutilizando el servicio de scoring.
- Actualizar `README.md` y `AGENTS.md`: endpoints de métricas, política de cache (qué se cachea y qué no, y por qué).

### Hito 7 — Vista Ops (backend)
- Endpoints bajo rol `OPS`: cola global de preguntas sin resolver (paginada: 50/100, muestra nombre del comprador, nunca email ni teléfono) ordenada por score; vista de salud por vendedor (una fila por seller con métricas resumen).
- `/actuator/metrics` restringido a rol Ops (vía reglas de Spring Security ya establecidas en Hito 2).
- Actualizar `README.md` y `AGENTS.md`: alcance y límites del rol Ops.

### Hito 8 — Observabilidad y resiliencia (backend)
- Filtro que genera/propaga `X-Correlation-Id` en request y respuesta, incluido en el MDC de logging; logs nunca incluyen parámetros ni cuerpos de request.
- Logs estructurados, métricas básicas de aplicación (`/actuator/metrics`, solo Ops) pensando en picos de tráfico.
- Activar el seed de volumen (200.000 órdenes en 2 años, apagado por defecto) para validar paginación/índices con datasets grandes; medir tiempos de respuesta de listados y métricas.
- Actualizar `README.md` y `AGENTS.md`.

---

### Bloque 2 — Frontend (recién tras completar Bloque 1)

#### 0. Arquitectura y Estilo del Frontend (aplica desde el primer hito del Bloque 2)

**Arquitectura de carpetas: por feature, separando por responsabilidad.**

```
src/
  app/        # router, providers (QueryClient, auth), layout de la app y rutas protegidas
  features/   # auth, orders, questions, metrics, ops — cada una con api/, components/, hooks/ y pages/
  shared/     # cliente HTTP (axios), componentes genéricos (botón, tabla, etiqueta de estado), formato de fechas y montos
  test/       # utilidades de test (render con providers, mocks comunes)
```

Reglas (se validan en code review y aplican desde el Bloque 2.1):
- `shared/` no importa de `features/` ni de `app/` (dependencia en un solo sentido: `app` → `features` → `shared`).
- Una feature usa otra **solo** a través de su `index.ts` (barrel export); nunca importando un archivo interno de otra feature (ej. `features/orders` no importa `features/questions/components/X` directo, sino lo que `features/questions/index.ts` exponga).
- Dentro de una feature: las llamadas HTTP van en `api/`, la lógica de datos (TanStack Query, estado derivado) en `hooks/`, los componentes de `components/`/`pages/` solo muestran (reciben datos/props, sin fetch directo).
- Carpetas creadas solo cuando hay algo que poner (no crear `components/`/`hooks/` vacíos "por las dudas").

**Estilo UX/UI: sobrio, de panel de gestión, solo con Tailwind (sin librería de componentes).**
- Fondo `gray-50`, texto `gray-900`; tarjetas y tablas blancas con borde `gray-200` y `rounded-lg`.
- Color principal `blue-700` (hover `blue-800`). Ítem activo del menú: `bg-blue-50` + `text-blue-800`.
- Menú lateral fijo y contraíble (`w-60` expandido / `w-16` contraído), íconos SVG propios (sin librería de íconos), agrupado según rol:
  - Vendedor: grupo "Resumen" (Métricas) y grupo "Gestión" (Órdenes, Preguntas pendientes).
  - Ops: grupo "Operaciones" (Preguntas, Vendedores).
  - Al pie del menú: email del usuario logueado y acción "Salir".
- Barra superior fija con el nombre de la sección actual; para el vendedor incluye además buscador de comprador y botón "Responder preguntas" (cuando esas pantallas existan, Bloque 2.3+).
- Contenido centrado con `max-w-6xl`. Login: tarjeta centrada y angosta, independiente del layout con menú.
- Toda pantalla con datos maneja sus 3 estados: carga, error (con acción "Reintentar") y vacío.
- Estados de orden/pregunta y niveles de prioridad como etiquetas de color que **incluyen el texto** (no solo color, por accesibilidad).
- Accesibilidad: `label` asociado a cada campo, foco visible (`focus-visible`), mensajes de error con `role="alert"`, todo accionable navegable por teclado.
- Textos de la interfaz en español rioplatense ("vos", no "tú"/"usted" salvo convención ya usada).

**Responsive: mobile-first, de 360px a escritorio, con los breakpoints estándar de Tailwind (`sm`/`md`/`lg`/`xl`).**
- Menú lateral: oculto por defecto en pantallas chicas, se abre con un botón como panel superpuesto (overlay); se cierra al elegir una opción, al tocar afuera del panel, o con la tecla Escape. En escritorio (`lg:` en adelante) queda fijo en el layout y conserva el modo contraíble.
- Barra superior: el buscador y el botón de acción se acomodan sin desbordar (se apilan o colapsan en pantallas chicas).
- Tarjetas y filtros pasan a una sola columna en mobile; las tablas tienen su propio scroll horizontal (contenedor con `overflow-x-auto`), nunca la página entera.
- La página nunca tiene scroll horizontal propio; los botones y controles táctiles tienen tamaño cómodo para tocar (mínimo ~40px de alto).
- Esta regla aplica a **todas** las pantallas del Bloque 2, no solo a las nuevas: cada hito que agregue una pantalla la entrega responsive desde el principio (no es un hito aparte al final).

#### 1. Login, Auth y Navegación (Frontend Hito 2)
- `frontend/package.json`: agregar React Router, axios, `@testing-library/react`, `@testing-library/jest-dom`, `jsdom`, y Tailwind + `@tailwindcss/vite` (adelantado del Hito 3: el estilo UX/UI ya definido para esta pantalla usa clases Tailwind).
- Estructura inicial `src/app/` (router, providers, layout con menú lateral/barra superior) y `src/shared/` (cliente axios, formato de fechas/montos); primera feature: `src/features/auth/` (`api/`, `hooks/`, `pages/`).
- Pantalla de login (tarjeta centrada angosta; email/password → `POST /api/auth/tokens` → guarda JWT en `sessionStorage`); tras loguearse, el vendedor cae en Métricas (mientras no exista esa pantalla, cae en Órdenes) y Ops cae en su cola; un 401 redirige al login. Menú lateral condicionado por rol (grupos "Resumen"/"Gestión" para vendedor, "Operaciones" para Ops), contraíble en escritorio y como panel superpuesto en mobile.
- ADR de sessionStorage documentado en `docs/adr/`.
- Al introducir React Router: validar que el `Dockerfile` del Hito 0.1 sigue funcionando al recargar una ruta interna (fallback a `index.html` en el backend) y que Spring Security deja públicos los archivos estáticos del frontend compilado.

#### 2. Órdenes (Frontend Hito 3)
- `frontend/package.json`: agregar `@tanstack/react-query` (Tailwind ya instalado desde el Bloque 2.1).
- Nueva feature `src/features/orders/` (`api/`, `hooks/`, `components/`, `pages/`); componentes compartidos de tabla/etiquetas/estado vacío-error-carga en `src/shared/`.
- Página de listado de órdenes con filtros reflejados en la URL (querystring), paginado por cursor; en mobile, filtros en una columna y tabla con scroll horizontal propio.
- Detalle de orden en `/orders/:id` con acción de cambiar estado; cancelar y devolver piden confirmación explícita (modal/dialog) antes de ejecutar.

#### 3. Preguntas (Frontend Hito 4)
- Nueva feature `src/features/questions/` (`api/`, `hooks/`, `components/`, `pages/`); usa `orders` solo a través de su `index.ts` (ej. para el link a `/orders/:id`).
- Responder/resolver preguntas desde el detalle de la orden, mostrando nivel, puntaje y desglose como etiquetas de color con texto.
- Pantalla de preguntas pendientes del vendedor (botón "Responder preguntas" de la barra superior) con enlace directo al detalle de la orden.
- Escape al renderizar (nunca `dangerouslySetInnerHTML`). Refetch automático al responder y al volver a la pestaña (`focus`/`visibility` vía TanStack Query).

#### 4. Métricas (Frontend Hito 6)
- `frontend/package.json`: agregar `recharts`.
- Nueva feature `src/features/metrics/` (`api/`, `hooks/`, `components/`, `pages/`).
- Pantalla de Métricas (pasa a ser el destino post-login del vendedor); cards de métricas + gráfico de línea (Recharts, eje Y desde 0) para la serie de facturación; cards en una columna en mobile.

#### 5. Vista Ops (Frontend Hito 7)
- Nueva feature `src/features/ops/` (`api/`, `hooks/`, `components/`, `pages/`).
- Pantalla separada para rol OPS (menú según rol: cola global de preguntas sin resolver + vista de salud por vendedor), oculta/inaccesible para rol SELLER.

#### 6. CSP y Cierre de Documentación (Frontend Hito 8)
- CSP restrictiva para scripts en el frontend, agregada solo tras validar que no rompe el dev server (Vite) ni el build de producción.
- Revisión final de que la estructura por feature y las reglas de import (shared no importa de features/app, features solo vía index.ts) se mantuvieron en los hitos anteriores; reorganizar si quedó algo fuera de convención, sin cambiar comportamiento.
- Cierre de `README.md` y `AGENTS.md`: versión final consolidada con todas las decisiones de arquitectura y convenciones para nuevos ingenieros + sus asistentes de IA.

## Todo List

### Bloque 1 — Backend y Base de Datos
- [x] Hito 0 (Backend+Frontend): arranque conjunto, Vite host/port/allowedHosts, CORS health, `/actuator/health` público, pantalla "backend conectado", tests, README/AGENTS initial.
- [x] Hito 0.1 (Backend+Repo): .gitignore/.dockerignore sin compilados, Dockerfile multi-stage (Node build + Java 17, todo en 8080, sin Compose), README con comando único y sección Docker, README "Uso de IA" (2 casos reales a confirmar con el usuario), AGENTS.md con checklist de cierre de hito, limpieza de dependencias sin usar.
- [x] Hito 1 (Backend): esquema Flyway de dominio (sellers/buyers/products/orders/order_items/questions/notifications) con seller_id + claves compuestas, entidades y paquetes por capa, seed Java de dominio, docs actualizadas.
- [x] Hito 2 (Backend): login JWT HS256 (1h, APP_JWT_SECRET, rate limit 5/15min por email+IP, `POST /api/auth/tokens`) con tabla app_users y usuarios demo, Swagger (springdoc) adelantado con rutas públicas en Security, documentando códigos de error por endpoint, y apagable por env var, aislamiento por sellerId (404 cruzado), CORS también en 401/403, ADR de sessionStorage, docs actualizadas.
- [x] Hito 3 (Backend): máquina de estados de órdenes con PATCH de estado (409 en conflicto), listado paginado por cursor (30 días/20/100) con filtros en query, ARS y zona horaria AR, docs actualizadas.
- [x] Hito 4 (Backend): endpoint público `/api/buyer` (413/429/409, lock pesimista), validación de texto, scoring con tests, ciclo OPEN/RESOLVED vía `PATCH /api/questions/{id}/status`, producto ajeno a la orden → 400, ventana 30 días (404 fuera de rango), colas paginadas (50/100) sin PII, docs actualizadas.
- [x] Hito 5 (Backend): notificaciones extensibles (evento al crear pregunta, job cada 1 min, hasta 3 reintentos, no repetir aviso exitoso ni bajar de nivel, reintentar fallo de mismo nivel, sin PII), docs actualizadas.
- [x] Hito 6 (Backend): endpoints de métricas (revenue cacheado 5 min, preguntas en vivo), docs actualizadas.
- [x] Hito 7 (Backend): vista Ops de solo lectura (cola global + salud por vendedor), actuator/metrics restringido a Ops, docs actualizadas.
- [x] Hito 8 (Backend): correlación X-Correlation-Id, seed de volumen (200k órdenes) para validar performance, docs backend completas.

### Bloque 2 — Frontend
> Arquitectura por feature (`app/`, `features/*/{api,components,hooks,pages}`, `shared/`, `test/`), estilo UX/UI sobrio con Tailwind y diseño responsive mobile-first (ver "0. Arquitectura y Estilo del Frontend") aplican desde el primer ítem de esta lista.
- [x] Bloque 2.1 — Login, token en sessionStorage, menú por rol y ADR (Testing Library, jsdom y Tailwind incluidos, Tailwind adelantado del Hito 3); estructura inicial `app/`, `shared/`, `features/auth/`.
- [x] Bloque 2.2 — Órdenes: listado con filtros en URL, cursor, y detalle con cambio de estado (confirmación en cancelar/devolver); feature `features/orders/` (TanStack Query agregado).
- [x] Bloque 2.3 — Preguntas: en detalle de orden y pantalla de pendientes del vendedor con enlace a orden; feature `features/questions/`.
- [x] Bloque 2.4 — Métricas: cards y gráfico Recharts; feature `features/metrics/`.
- [x] Bloque 2.5 — Vista Ops: cola global y salud por seller; feature `features/ops/`.
- [x] Bloque 2.6 — CSP restrictiva, verificación de convenciones de arquitectura/estilo/responsive en todas las pantallas, y cierre de documentación (README.md y AGENTS.md finales).

> A partir del Hito 0.1, todo hito (backend o frontend) se cierra solo si cumple el "Checklist de cierre de hito" (tests de error/límite con una regla rota a propósito, ningún GET escribe, URLs sin verbos con códigos correctos, sin dependencias/compilados sobrantes, Dockerfile/README/Swagger al día).

## 9. MEJORAS

> A partir de este punto, toda mejora nueva sobre el proyecto ya entregado (Bloques 1 y 2) se documenta acá, como una sub-sección numerada, en vez de crear un archivo de plan aparte.

### 9.1. Mejoras UX en listados (Órdenes / Preguntas) — completo (7/7 puntos)

Mejoras de UX/UI sobre las pantallas de listado del dashboard (`/orders`, `/questions`, `/ops/questions`) y el detalle de orden (`/orders/:id`), implementadas punto por punto con verificación en desktop y 375px.

**1. Skeletons en vez de spinners**
- `shared/components/Skeleton.tsx`: `Skeleton` (bloque base animado) + `TableSkeleton`, `CardListSkeleton`, `OrderDetailSkeleton`, `MetricsSkeleton` (layouts con la forma del contenido final).
- Reemplaza el spinner genérico en: `OrderListPage`, `OrderDetailPage`, `PendingQuestionsPage`, `OpsQuestionsPage`, `SellersHealthPage`, `OrderQuestionList`, `MetricsPage`.

**2. `totalCount` en el backend de órdenes**
- `OrderRepository#countBySeller`: query `COUNT` con los mismos filtros que `findPageBySeller` (status/buyer/fecha), ignorando el cursor — refleja el total de todas las páginas.
- `OrderService.OrderPage` ahora es `(orders, nextCursor, totalCount)` — cambio aditivo, no rompe el contrato existente.
- Tests nuevos en `OrderControllerTest`: `totalCount` estable entre páginas del mismo filtro, y reflejando un filtro de `buyer` que acota a 1 resultado.
- Frontend: `OrderPage` (`ordersApi.ts`) incluye `totalCount: number`.

**3. "Página X de Y" + rango ("Mostrando A–B de N")**
- `shared/components/PageRangeInfo.tsx`: texto puro, recibe `page/totalPages/rangeStart/rangeEnd/total` ya calculados por cada pantalla.
- Botones Anterior/Siguiente deshabilitados en los extremos (primera/última página).

**4. Tamaño de página fijo en 10 (sin selector)**
- Se evaluó un selector 10/20/50 con default 20; **tras probarlo se descartó** por agregar complejidad/inconsistencia sin beneficio claro.
- Decisión final: tamaño de página **fijo en 10** en las tres pantallas paginadas (`OrderListPage`, `PendingQuestionsPage`, `OpsQuestionsPage`), sin selector visible.
- `shared/components/Pagination.tsx`: componente **único**, usado de forma idéntica por las tres pantallas — mismo layout, misma posición de "Página X de Y" + rango (izquierda) y botones Anterior/Siguiente página (derecha). Reemplaza al anterior `OffsetPagination.tsx` (eliminado).
- Órdenes usa paginación por cursor (`nextCursor`, con stack de cursores previos en `useOrderFilters` para "Anterior"); Preguntas (vendedor y Ops) usa paginación por offset (`page/size/total`, ya soportado por el backend). Ambas exponen las mismas props a `Pagination`.

**5. Limpieza de estado al paginar + scroll al tope**
- Las filas de las tablas (`OrderTable`, `QuestionQueueTable`) son stateless (sin selección/expansión propia), así que no había estado "colgado" entre páginas más allá del scroll.
- `shared/useScrollToTopOnChange.ts`: hook que hace `window.scrollTo({ top: 0, behavior: 'smooth' })` cada vez que cambia el identificador de página (cursor/página actual). Se usa en las tres pantallas paginadas.
- Filtros y orden se preservan al paginar (viven en la URL / estado del padre, no se tocan al cambiar de página).

**6. Spacing unificado en el detalle de orden**
- `OrderDetailPage.tsx`: antes mezclaba `mt-4`/`mt-6` inline con `mb-3` en encabezados de sección, dejando "Preguntas" pegado al final de la tabla de ítems.
- Ahora: una sola escala de espaciado — contenedor raíz `gap-6` entre secciones hermanas (volver, tarjeta de cabecera, Ítems, Preguntas), `gap-3`/`gap-4` internos consistentes en cada sección.

**7. Vistas de tarjeta responsive (< `md`)**
- `OrderTable` y `QuestionQueueTable`: `<table>` real desde `md` (`hidden md:block`), lista de tarjetas (`<ul>`, `md:hidden`) por debajo de `md` — nunca ambas visibles a la vez, nunca scroll horizontal forzado en mobile.
- Tarjeta de orden: código de orden + badge de estado, fecha, comprador + total, botón "Ver detalle" (alto táctil `h-10`, ancho completo).
- Tarjeta de pregunta: celda de orden (link o texto, según la pantalla) + badge de prioridad, fecha, texto de la pregunta (`line-clamp-2`), comprador.
- `Pagination` ya usa botones `h-10`, cumpliendo el tamaño táctil también en mobile.

**Verificación**
- `npx tsc --noEmit`, `npx eslint src`, `npx vitest run` (suite completa) en verde después de cada punto y al finalizar.
- Verificación visual en desktop y 375px (Preview/redimensionado de ventana) confirmada por el usuario tras el punto 7.

**Nota de proceso**
- Durante esta sesión se detectó que la herramienta de lectura de archivos devolvía contenido obsoleto/cacheado para algunos archivos editados repetidamente en la misma sesión. Mitigación aplicada: contrastar siempre con `grep_search`/`cat` por terminal antes de confiar en una lectura para decidir un edit.

### 9.2. Mejoras visuales y de UX (segunda ronda)

Mejoras puntuales sobre pantallas ya entregadas (Órdenes, Métricas, Preguntas pendientes, Detalle de orden, Ops/Vendedores) y sobre componentes compartidos (`Button`, `Pagination`, `AppLayout`). Cada hito es corto, se cierra solo si pasa `npx tsc --noEmit`, `npx eslint src` y `npx vitest run` (agregando los tests que correspondan según el "Checklist de cierre de hito" de [AGENTS.md](AGENTS.md)), y se verifica visualmente en desktop y 375px.

**Decisiones ya confirmadas con el usuario (no se re-preguntan):**
- Botones de orden: **CANCELLED y RETURNED** pasan a variante nueva `danger` (visualmente igual a `secondary`, solo texto/ícono rojo), con modal de confirmación específico (código de orden + "No se puede deshacer", botón de confirmar repite la acción, ej. "Cancelar orden"/"Marcar como devuelta", botón de salir dice "Volver"). El resto de las transiciones (único botón disponible y no destructivo, ej. PAID, PREPARING, SHIPPED→DELIVERED) quedan como botón primario (azul) sin modal, igual que hoy.
- Métricas: solo se invierte el orden de las secciones (Preguntas arriba, Facturación abajo), sin cambiar su contenido interno salvo lo pedido en otros puntos de este plan.
- Preguntas pendientes (`/questions`): se agrega filtro `urgentOnly` (query param en URL) en frontend + backend, con el mismo criterio de "urgente" (nivel HIGH/CRITICAL, sin resolver) que usa la tarjeta "Urgentes" de Métricas.
- Indicador de pregunta pendiente en la fila de orden: campo nuevo `hasOpenQuestions` calculado en la misma query del listado de órdenes (sin N+1), mismo criterio de "sin resolver" que preguntas pendientes.
- Badge de contador en el menú ("Preguntas pendientes 26"): reusa `GET /api/metrics/questions` (`unresolvedCount`, ya sin cache) desde `AppLayout`; se oculta si es 0; se refresca tras responder una pregunta (sin polling).
- Nombre de la app: "Panel del vendedor" (reemplaza "Seller Dashboard" en sidebar, login y `<title>`); título de pestaña del navegador como "Sección · Panel del vendedor".
- Columna Email de la tabla de órdenes: se elimina sin fijar su espacio a otra columna; Estado/Ítems/Total/Fecha se ajustan a su contenido (Total alineado a la derecha), Comprador toma el ancho sobrante. El ícono de pregunta pendiente va junto al nombre del comprador.
- Fila de orden clickeable: implementado con un `<a>` real "stretched" dentro de la celda del comprador (no `onClick` en `<tr>`), para preservar teclado/Ctrl+clic/clic del medio; nombre del comprador pasa a texto normal (no azul), con hover de fondo en toda la fila y foco visible.
- Columna "Variación" en tabla Vendedores (Ops): una sola columna nueva junto a "Facturación (30d)", calculada **7 días actuales vs 7 días previos** (misma fórmula/servicio que la variación de Métricas, no la ventana de 30 días de la columna vecina), con tooltip aclarando el período. Sin umbral especial: sube=verde+▲, baja=rojo+▼, cero=gris sin flecha, sin período anterior=gris/guion — misma regla que el componente `Change` de Métricas.
- Paginación (`Pagination.tsx`): se elimina el texto "Mostrando A–B de N" (se mantiene "Página X de Y"); ambos botones pasan a variante `secondary` simétrica ("Anterior" / "Siguiente", sin texto "página" duplicado); en mobile quedan en una sola fila `justify-between` (Anterior · "X de Y" centrado · Siguiente), deshabilitados (no ocultos) en los extremos para que el layout no salte.
- Sin librerías nuevas: flechas de texto (▲ ▼ =), Tailwind, `Intl.NumberFormat`.

## Assumptions
- El resto de los ítems del pedido (badge de variación en Métricas, eje Y sin decimales + título del gráfico, "Actualizado hace X min", fechas relativas en Órdenes, separar color Cancelada/Devuelta, placeholder más corto, ocultar número de prioridad + tooltip, antigüedad relativa en preguntas pendientes, ocultar desglose de score detrás de un colapsable, espaciado Ítems/Preguntas, números a la derecha en ítems de orden, sentence case global, formato de fecha argentino en inputs) no presentaron ambigüedad relevante adicional; se implementan tal como los describió el usuario en el pedido original.
- `formatArs` ya usa `Intl.NumberFormat('es-AR', { style: 'currency', ... })`; el formato corto del eje Y ("$6M", "$4,5M") es una función nueva separada (no reemplaza `formatArs` en el resto de la app).
- El componente `Change` (flecha + color + texto) se crea una sola vez en `shared/components/` y lo usan tanto la tarjeta de Métricas como, si aplica, otros lugares futuros; cada consumidor le pasa su propio valor ya calculado por el backend correspondiente.

## Detailed Changes

### Hito A — Botón primario/secundario + modal de confirmación en órdenes
- `frontend/src/shared/components/Button.tsx`: agregar variante `danger` (mismas clases base que `secondary`, texto/ring rojo en vez de gris; sin tocar `primary`/`secondary` existentes).
- `frontend/src/features/orders/components/orderStatusLabels.ts`: mapear qué estados usan `danger` (CANCELLED, RETURNED) vs `primary`.
- `frontend/src/features/orders/components/OrderStatusActions.tsx`: usar la variante correspondiente por estado; modal de confirmación con mensaje específico por acción (código de orden vía `formatOrderCode`, texto "No se puede deshacer", botón de confirmar con el verbo de la acción, botón de salir "Volver").
- `frontend/src/shared/components/ConfirmDialog.tsx`: generalizar `confirmLabel`/botón de cancelar si hace falta soportar el texto "Volver" sin romper otros usos.
- Tests: `OrderStatusActions` (nuevo o ampliar existente) cubriendo variante visual por estado, contenido del modal para CANCELLED y RETURNED, y que PAID/PREPARING/SHIPPED→DELIVERED siguen sin modal.

### Hito B — Orden de secciones y badge de variación en Métricas
- `frontend/src/features/metrics/pages/MetricsPage.tsx`: invertir orden (Preguntas primero, Facturación después).
- `frontend/src/shared/components/Change.tsx` (nuevo): recibe un porcentaje (`number | null`) y renderiza ▲/▼/= con color (verde/rojo/gris) y `Intl.NumberFormat('es-AR', { maximumFractionDigits: 1, signDisplay: 'exceptZero' })`; `null` → texto "Sin datos de la semana anterior"/equivalente gris.
- `MetricCard.tsx` o `MetricsPage.tsx`: tarjeta "Semana actual" usa `Change` visible (no escondido en el subtítulo gris).
- Tests: `Change` con casos suba/baja/cero/null.

### Hito C — Gráfico de facturación: eje Y corto + título
- `frontend/src/shared/format.ts`: nueva función de formato corto para montos grandes (ej. `formatArsShort`: "$6M", "$4,5M"), sin tocar `formatArs`.
- `frontend/src/features/metrics/components/RevenueChart.tsx`: `tickFormatter` usa el nuevo formato corto; agregar título visible "Facturación semanal" sobre el gráfico.
- Tests: formato corto con casos de millones/miles/decimales.

### Hito D — Texto "Actualizado hace X min"
- `frontend/src/shared/format.ts`: función de tiempo relativo corto (ej. `formatRelativeMinutes`) a partir de un timestamp ISO.
- `MetricsPage.tsx`: reemplazar "Calculado … (datos cacheados hasta 5 min)" por "Actualizado hace X min" (Facturación) y adaptar el texto de Preguntas si corresponde a lenguaje no técnico equivalente.
- Tests: función de tiempo relativo con distintos deltas.

### Hito E — Tarjetas de preguntas clickeables + filtro `urgentOnly`
- Backend: endpoint de cola de preguntas del vendedor acepta parámetro `urgentOnly` (reutilizando el criterio HIGH/CRITICAL ya usado en el cálculo de `urgentCount` de métricas); tests de controller/service para el filtro.
- `frontend/src/features/questions/api/questionsApi.ts` y hook correspondiente: soportar `urgentOnly` como query param.
- `frontend/src/features/questions/pages/PendingQuestionsPage.tsx`: leer `urgentOnly` de la URL y aplicarlo al fetch.
- `MetricsPage.tsx`: tarjetas "Sin resolver" y "Urgentes" son links a `/questions` y `/questions?urgentOnly=true` respectivamente.
- Tests: filtro backend (unit/integration) y navegación del link en frontend.

### Hito F — Fechas relativas en Órdenes
- `frontend/src/shared/format.ts`: función de fecha relativa corta ("Hoy 11:22", "Ayer 21:22", y fecha corta sin año para el resto).
- `OrderTable.tsx` (desktop + card mobile): usar la nueva función en vez de `formatDateTime`.
- Tests: casos hoy/ayer/otros días.

### Hito G — Formato de fecha argentino en los inputs de filtro
- `frontend/src/features/orders/components/OrderFiltersBar.tsx`: resolver la inconsistencia mm/dd/yyyy vs dd/mm/yyyy en los inputs `type="date"` (vía `lang="es-AR"` en el documento o un datepicker propio, a definir en el hito según lo que funcione sin agregar dependencias).
- Tests: render de los inputs con el locale esperado (si es verificable en jsdom) o test manual documentado si no lo es.

### Hito H — Columna Email fuera, totales alineados, fila clickeable
- `frontend/src/features/orders/components/OrderTable.tsx`: quitar columna Email; columnas Estado/Ítems/Total/Fecha ajustadas a contenido, Total alineado a la derecha con `font-variant-numeric: tabular-nums`, Comprador toma el ancho sobrante; fila clickeable vía `<a>` "stretched" en la celda de comprador (nombre en texto normal, hover de fila, foco visible).
- Tests: navegación al hacer click en cualquier punto de la fila (donde no haya otro control), accesibilidad del link.

### Hito I — Separar color Cancelada/Devuelta + placeholder del buscador
- `frontend/src/features/orders/components/orderStatusLabels.ts`: `CANCELLED` pasa a tono gris, `RETURNED` queda en rojo/naranja (a definir el tono exacto disponible en `StatusBadge`).
- `OrderFiltersBar.tsx`: placeholder "Buscar orden o comprador".
- Tests: tono de badge por estado si está cubierto hoy; snapshot/assert del placeholder.

### Hito J — Indicador de pregunta pendiente en la fila de orden
- Backend: `GET /api/orders` agrega `hasOpenQuestions` por orden, calculado en la misma query (EXISTS/LEFT JOIN agregando sobre preguntas `OPEN`), sin N+1; tests de repository/controller.
- `frontend/src/features/orders/api/ordersApi.ts`: tipo `OrderSummary` incluye `hasOpenQuestions`.
- `OrderTable.tsx`: ícono de globo de diálogo (SVG propio, sin librería) junto al nombre del comprador cuando `hasOpenQuestions` es true.
- Tests: query backend (orden con/sin preguntas abiertas) y render condicional del ícono.

### Hito K — Preguntas pendientes: prioridad sin número + antigüedad relativa
- `frontend/src/features/questions/components/questionLabels.ts` / `QuestionQueueTable.tsx`: badge de prioridad muestra solo el nivel ("Crítica"), el puntaje pasa a `title`/tooltip accesible.
- Reemplazar fecha absoluta por antigüedad relativa ("hace 29 d" en rojo si supera un umbral a definir, "hace 3 h" en gris en caso contrario) reutilizando o extendiendo `formatHoursAge`.
- Tests: tooltip con el puntaje, formato y color de la antigüedad relativa en distintos rangos.

### Hito L — Badge de contador en el menú
- Backend: sin cambios (reusa `GET /api/metrics/questions`).
- `frontend/src/app/AppLayout.tsx`: hook que trae `unresolvedCount` y lo muestra como badge junto a "Preguntas pendientes" (oculto si es 0); invalidar/refrescar tras responder una pregunta (vía TanStack Query, sin polling nuevo).
- Tests: badge visible/oculto según el valor, actualización tras responder.

### Hito M — Detalle de orden: desglose de score colapsable + espaciado + números a la derecha
- `frontend/src/features/questions/components/ScoreBreakdownDetail.tsx`: envolver detrás de un `<details>`/colapsable "¿Por qué esta prioridad?" (cerrado por defecto).
- `frontend/src/features/orders/pages/OrderDetailPage.tsx`: igualar el espaciado entre "Ítems" y "Preguntas" al que ya existe entre la tarjeta principal e "Ítems".
- `frontend/src/features/orders/components/OrderItemsTable.tsx`: alinear columnas numéricas (precio/cantidad/subtotal) a la derecha con `tabular-nums`.
- Tests: colapsable abre/cierra (accesible por teclado), snapshot de alineación si aplica.

### Hito N — Sentence case global + nombre de la app
- Revisar títulos de sección, etiquetas de tarjetas y encabezados de página en todo el frontend: pasar a sentence case, dejando mayúsculas solo en encabezados `<th>` de tabla.
- `frontend/index.html`, `AppLayout.tsx`, `LoginPage.tsx`: "Seller Dashboard" → "Panel del vendedor"; título de pestaña "Sección · Panel del vendedor".
- Tests: ajustar snapshots/asserts de texto que hoy esperan mayúsculas o el nombre viejo.

### Hito O — Columna Variación en tabla Vendedores (Ops)
- Backend: `OpsHealthService`/`SellerHealthResponse` agregan variación 7 días actuales vs 7 días previos, reutilizando el cálculo ya usado para la variación de Métricas (mismo criterio de estados PAID/PREPARING/SHIPPED/DELIVERED por fecha de creación); `null` si el período anterior es 0.
- `frontend/src/shared/components/Change.tsx` (del Hito B): reutilizado también en `SellersHealthPage.tsx`, columna nueva "Variación" junto a "Facturación (30d)" con tooltip explicando el período de 7 días.
- Tests backend: suba, baja, cero y período anterior en 0 (igual cobertura pedida para Métricas). Tests frontend: columna renderizada con cada caso.

### Hito P — Paginación: quitar rango, botones simétricos, layout mobile
- `frontend/src/shared/components/PageRangeInfo.tsx` / `Pagination.tsx`: quitar "Mostrando A–B de N"; dejar "Página X de Y"; ambos botones en variante `secondary`, mismo tamaño, textos "Anterior"/"Siguiente".
- `Pagination.tsx`: layout mobile en una fila `justify-between` (Anterior · info de página centrada · Siguiente), deshabilitados en los extremos.
- Tests: ajustar tests existentes de `Pagination`/páginas que la usan (texto eliminado, nuevos labels), caso disabled en extremos.

## Todo List
- [x] Hito A — Botón primario/secundario (danger) + modal de confirmación específico en órdenes.
- [x] Hito B — Reordenar Métricas (Preguntas arriba) + componente `Change` con badge de variación.
- [x] Hito C — Eje Y del gráfico sin decimales (formato corto) + título "Facturación semanal".
- [x] Hito D — "Actualizado hace X min" en vez de lenguaje de cache.
- [x] Hito E — Tarjetas de preguntas clickeables + filtro `urgentOnly` (frontend + backend).
- [x] Hito F — Fechas relativas en la tabla de Órdenes.
- [x] Hito G — Formato de fecha argentino en los inputs de filtro de Órdenes.
- [x] Hito H — Quitar columna Email, totales a la derecha (tabular-nums), fila completa clickeable.
- [x] Hito I — Separar color Cancelada (gris) de Devuelta (rojo/naranja) + placeholder corto del buscador.
- [x] Hito J — Indicador de pregunta pendiente en la fila de orden (backend + frontend).
- [x] Hito K — Prioridad sin número (tooltip) + antigüedad relativa en preguntas pendientes.
- [x] Hito L — Badge de contador de preguntas pendientes en el menú.
- [x] Hito M — Desglose de score colapsable + espaciado Ítems/Preguntas + números a la derecha en ítems.
- [x] Hito N — Sentence case global + renombrar "Seller Dashboard" a "Panel del vendedor".
- [x] Hito O — Columna "Variación" (7d) en la tabla Vendedores de Ops, con tests de suba/baja/cero/null.
- [x] Hito P — Paginación: quitar rango, botones simétricos, layout mobile sin solapamiento.

### 9.3. Login compartido (vendedor/Ops) y nombre de app por rol — completo

El login ya era compartido (sin selector de rol) y ya redirigía según el rol recibido del backend; esta mejora ajusta textos, agrega el nombre de app dependiente de rol en el layout, y pule detalles de accesibilidad/estado de carga del botón de submit.

**Decisiones confirmadas con el usuario:**
- Título del login: "Ingresá a tu cuenta". Subtítulo: "Para vendedores y equipo de operaciones.".
- Redirección post-login: vendedor → `/metrics` (sin cambios); **Ops se mantiene en `/ops/questions`** (no se cambia a `/ops/sellers`, a pesar de haberse mencionado en el pedido original — se confirmó explícitamente mantener el comportamiento existente).
- Nombre de la app en el layout (sidebar + título de pestaña) depende del rol de la cuenta logueada: "Panel del vendedor" para `SELLER`, "Operaciones" para `OPS`.
- Título de pestaña en `/login`: "Ingresar" (sin el patrón "Sección · App", ya que en el login todavía no hay rol). En el resto de las pantallas se mantiene el patrón "Sección · Nombre de app según rol" (ej. "Órdenes · Panel del vendedor", "Vendedores · Operaciones").
- Mensaje de error de login genérico: "Email o contraseña incorrectos." (ya existente, sin cambios).
- Email con `type="email"` y `autocomplete="username"`, contraseña con `autocomplete="current-password"` (ya existentes, sin cambios).
- Botón de mostrar/ocultar contraseña con `aria-label` que cambia según el estado (ya existente, sin cambios).
- Botón "Ingresar" con estado de carga "Ingresando…" (nuevo, vía prop `loadingText` agregada a `Button`) y deshabilitado mientras espera (ya existente vía `isLoading`, reutilizado).

**Cambios:**
- `frontend/src/shared/components/Button.tsx`: nueva prop opcional `loadingText` (default `"Cargando…"`); `LoginPage` pasa `loadingText="Ingresando…"`.
- `frontend/src/features/auth/pages/LoginPage.tsx`: heading → "Ingresá a tu cuenta", subtítulo → "Para vendedores y equipo de operaciones.", `useDocumentTitle('Ingresar', '')` (título de pestaña standalone, sin concatenar con el nombre de app).
- `frontend/src/shared/useDocumentTitle.ts`: segundo parámetro opcional `appName` (default `"Panel del vendedor"`); si `appName` es `''`, el título es solo `section` sin separador — así el login puede pedir un título standalone sin duplicar lógica de formateo.
- `frontend/src/app/AppLayout.tsx`: nueva función `appNameForRole(role)` ("Panel del vendedor" / "Operaciones"); el nombre se usa en la marca del sidebar, se pasa a `useDocumentTitle` como `appName`, y sirve de fallback del `<h1>` de la barra superior si una ruta no tiene título de sección mapeado.
- Sin cambios en `postLoginPath.ts` (ya redirigía `SELLER→/metrics`, `OPS→/ops/questions`), ni en validaciones/autocomplete/aria-label del formulario (ya cumplían lo pedido).

**Tests:**
- `LoginPage.test.tsx`: heading/subtítulo nuevos y `document.title === 'Ingresar'`; nuevo caso de "Ingresando…" + botón deshabilitado mientras la promesa de login no resuelve.
- `AppLayout.test.tsx`: nuevos casos para rol Ops — marca del sidebar "Operaciones" y título de pestaña "Sección · Operaciones".
- `useDocumentTitle.test.ts`: sin cambios (contrato por defecto intacto); el nuevo parámetro `appName` se cubre indirectamente vía los tests de `AppLayout`/`LoginPage`.

**Verificación:** `npx tsc --noEmit`, `npx eslint src` y `npx vitest run` (suite completa, 18 archivos/119 tests) en verde.

### 9.4. Convención de tipos del frontend (`features/<feature>/types/`) — completo

Reorganización pura de tipos (sin cambios de comportamiento, contratos ni de la estructura `api/hooks/components/pages`): los modelos de negocio y DTOs que vivían inline en cada `api/*.ts` pasan a una carpeta `types/` dedicada por feature, documentada como convención permanente en [AGENTS.md](AGENTS.md).

**Convención aplicada (ver AGENTS.md → "Arquitectura del frontend" → "Convención de tipos"):**
- `features/<feature>/types/<nombre>.dto.ts`: contratos de request/response de ese `api/*.ts`.
- `features/<feature>/types/<nombre>.types.ts`: enums/tipos de dominio reutilizados por el DTO y por otro código de la feature (ej. labels); **solo se crea si existe ese tipo** (no por uniformidad — `metrics` no tiene `.types.ts` porque no tiene un enum propio).
- `shared/types/`: solo tipos sin dueño claro, reusados por ≥2 features (único caso: `Tone`).
- Props simples/no reutilizadas quedan en su componente; tipos de uso local (`AuthStatus`, `RelativeAge`, etc.) no se mueven.
- Una feature sigue usando los tipos de otra solo vía su `index.ts` (sin cambios aquí: `ops` ya reexportaba `QuestionPage` de `questions`).

**Movimientos realizados:**
- `features/auth/api/authApi.ts` → `types/auth.dto.ts` (`LoginCredentials`, `TokenResponse`) + `types/auth.types.ts` (`Role`, `CurrentUser`).
- `features/orders/api/ordersApi.ts` → `types/orders.dto.ts` (`OrderSummary`, `OrderItem`, `OrderDetail`, `OrderPage`, `OrderListFilters`) + `types/orders.types.ts` (`OrderStatus`).
- `features/questions/api/questionsApi.ts` → `types/questions.dto.ts` (`Question`, `ScoreBreakdown`, `QuestionPage`, `QuestionQueueFilters`) + `types/questions.types.ts` (`QuestionStatus`, `PriorityLevel`).
- `features/metrics/api/metricsApi.ts` → `types/metrics.dto.ts` (`RevenueMetrics`, `WeeklyRevenuePoint`, `QuestionMetrics`); sin `.types.ts` (no hay enum propio).
- `features/ops/api/opsApi.ts` → `types/ops.dto.ts` (`SellerHealth`, `OpsQueueFilters`).
- `shared/components/StatusBadge.tsx` → `shared/types/status.types.ts` (`Tone`, ya reusado por `orderStatusLabels.ts` y `questionLabels.ts`); `StatusBadge.tsx` reexporta `Tone` para no romper a quien ya lo importaba de ahí.
- Ajuste puntual adicional: `AppLayout.tsx#appNameForRole` tipaba su parámetro como `'SELLER' | 'OPS'` inline en vez de reusar `Role` de `features/auth` — se corrigió al importar `Role`.
- Todos los `index.ts` (barrels) de cada feature se actualizaron para reexportar los tipos desde `types/` en vez de desde `api/*.ts`.
- No se encontraron tipos de negocio duplicados por declaración entre features (cada DTO vivía en un único `api/*.ts`); el único tipo genuinamente compartido era `Tone`.

**Verificación:** `npx tsc -b`, `npx eslint src` (0 errores; 1 warning preexistente de `react-refresh/only-export-components` en `AuthContext.tsx`, no relacionado), `npx vitest run` (18 archivos, 126 tests, todos en verde) y `npx vite build` (build de producción exitoso) — sin cambios de comportamiento ni de contratos.

### 9.5. Auditoría de backend y remediación selectiva — en curso (4/9 hallazgos aprobados)

Auditoría completa de `backend/` contra [AGENTS.md](AGENTS.md) (convenciones) y este plan (enunciado), producida en [docs/BACKEND-AUDIT-REPORT.MD](docs/BACKEND-AUDIT-REPORT.MD): 1 hallazgo High, 4 Medium, 4 Low, y 1 conflicto de documentación. El usuario revisó el reporte y aprobó exactamente 4 ítems para remediación inmediata; el resto queda documentado sin tocar hasta nueva aprobación explícita.

**Ítems aprobados y ejecutados:**

- **H-1 — `unresolved=false` no distinguía de `unresolved=true` (corregido con TDD)**: `QuestionService#listSellerQueue` tenía las dos ramas del `unresolvedOnly` llamando al mismo query filtrado por `OPEN`, así que pedir `unresolved=false` no devolvía las preguntas `RESOLVED`. Se escribió primero el test (`QuestionControllerTest#unresolvedFalseIncludesResolvedQuestionsWithinTheSameWindowAndSellerScope`), se corrió aislado y se confirmó que fallaba (`AssertionError` en el assert de totales), y recién entonces se corrigió: nuevo método `QuestionRepository#findBySellerIdAndCreatedAtAfter` (sin filtro de status) usado en la rama `unresolvedOnly=false`. Test re-corrido en verde; clase completa (`QuestionControllerTest`) en verde.
- **M-2 — Lógica duplicada en `NotificationService` (corregido)**: `evaluateAndNotify(UUID)` y el antiguo método privado equivalente repetían el mismo flujo de carga+scoring+escalación. Unificado: `evaluateAndNotify` ahora solo carga la pregunta por id y delega en el único `notifyIfOpen(Question)` compartido con `retryFailed()`. Sin cambio de comportamiento — verificado con `NotificationServiceTest` (6 tests) en verde.
- **L-1 — `MeController` accedía a `AppUserRepository` directamente (corregido)**: se creó `backend/src/main/java/com/hackerrank/challenge/service/UserService.java` (service concreto, inyección por constructor, `@Transactional(readOnly = true)`, método `findAuthenticatedUser(UUID)` que lanza `401` si no existe — mismo comportamiento que antes) y `MeController` ahora delega en él en vez de consultar el repositorio.
- **M-1 — Mapeo manual de `QuestionResponse`/`SellerHealthResponse` vs. MapStruct (documentado, sin migrar)**: decisión explícita del usuario de **no migrar** este mapeo a MapStruct (combina múltiples fuentes calculadas en runtime, no es un mapeo 1:1 de una entidad). Documentado en `AGENTS.md`, sección "Convenciones de capas y errores", para que no se proponga como mejora a futuro sin releer el motivo.

**No aprobados en esta ronda** (quedan en el reporte, sin tocar): M-3 (`NotificationDeliveryException` nunca se lanza en producción), M-4 (`backend/bin/` parcialmente trackeado en git), L-2 (query nativa de PostgreSQL en `avgResponseTimeSeconds`), L-3 (gap cosmético de Javadoc), L-4 (sin `equals`/`hashCode` en entidades JPA).

**Verificación:** `npm test` desde `frontend/` (corre Vitest + JUnit) — frontend 18 archivos/126 tests en verde, backend `BUILD SUCCESSFUL` (incluye el nuevo test de H-1), sin regresiones. [docs/BACKEND-AUDIT-REPORT.MD](docs/BACKEND-AUDIT-REPORT.MD) actualizado con el estado de cada ítem (corregido/documentado/no aprobado) y la lista exacta de archivos tocados.

### 9.6. Corrección de bugs (revisión de código) — completo (5/5)

Revisión de código del backend (sin sobreingeniería). Cada hito es mínimo y lleva un test que falla antes del arreglo.

- **Hito BUG-1 — Notificación inmediata sin transacción viva.** `QuestionEscalationListener` corre en `AFTER_COMMIT` y llama a `NotificationService#evaluateAndNotify`, que con `REQUIRED` se unía a la transacción ya cerrada: el registro `Notification` (SENT/FAILED) no se persistía, rompiendo idempotencia y tope de 3 intentos. Arreglo: `@Transactional(REQUIRES_NEW)` en `QuestionEscalationListener#onQuestionEscalated` (no en el service, para no romper su uso dentro de una transacción existente). Test: `NotificationCommitFlowTest` (sin `@Transactional` de clase), visto en rojo antes del arreglo.
- **Hito BUG-2 — Reevaluación programada con `@Transactional` muerto.** `QuestionReevaluationService#reevaluateOpenQuestions` llamaba a `reevaluateOne` por self-invocation (el proxy no aplica), sin sesión JPA en el hilo del scheduler → `LazyInitializationException` tragada por un `catch` vacío. Arreglo: `TransactionTemplate` (`REQUIRES_NEW`) por pregunta, carga con `findByIdWithOrder` y log del error en vez de silenciarlo.
- **Hito BUG-3 — Cursor de órdenes inválido devolvía 500.** `OrderService#decodeCursor` dejaba escapar `IllegalArgumentException`/`DateTimeParseException`. Arreglo: cualquier cursor mal formado → `400`.
- **Hito BUG-5 — Caché de TanStack Query compartida entre sesiones (frontend).** Al cerrar sesión no se limpiaba el `QueryClient`: otro vendedor logueándose en la misma pestaña podía ver datos del anterior (ej. facturación, con `staleTime` de 5 min y clave sin `sellerId`). Arreglo: `queryClient.clear()` en `login` y `logout` de `AuthProvider`. Test: `AuthContext.test.tsx`, visto en rojo antes.
- **Hito BUG-4 — Documentación y cierre.** `AGENTS.md` y este plan actualizados; suite backend completa en verde. Efecto colateral: al funcionar el job, `MetricsControllerTest`/`OpsHealthControllerTest` debieron borrar `notifications` antes de `questions` en su limpieza.
