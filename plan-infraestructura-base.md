# Plan: Setup Stack Seller Dashboard

## Summary
- Definir y dejar andando la estructura base (scaffold) del stack: Frontend React + TypeScript + Vite, Backend Spring Boot existente + H2 embebida en modo archivo (sin Docker ni Postgres).
- El proyecto debe correr únicamente con `npm install` + `npm start` (y `npm test`), sin pasos extra ni servicios externos.
- Sin reverse proxy: se respeta el mecanismo nativo del entorno HackerRank (frontend en 3000, backend en 8080, el cliente deriva la URL del backend reemplazando `3000` por `8080` en `window.location.host`, snippet tal cual de [PROJECT_FILES_INSTRUCTIONS.md](PROJECT_FILES_INSTRUCTIONS.md)).
- Persistencia con Spring Data JPA + H2 en modo archivo (`MODE=PostgreSQL` para compatibilidad de sintaxis a futuro), `ddl-auto=validate` y migraciones versionadas con Flyway.
- Seguridad: datos sensibles (credenciales DB) externalizados a `backend/.env`, solo backend (el frontend no maneja secretos). CORS/puertos/URLs quedan como están.
- Alcance: solo infraestructura/estructura. No incluye las features del challenge (órdenes, preguntas, notificaciones, métricas) — quedan para una iteración posterior.

## Assumptions
- Paquete base real verificado en el repo: `com.hackerrank.challenge` (ver [Application.java](backend/src/main/java/com/hackerrank/challenge/Application.java)). Las clases nuevas (`config.CorsConfig`, etc.) se crean bajo este paquete.
- Versión de Flyway: no se fija manualmente. Spring Boot 3.2.5 ya gestiona la versión compatible de `flyway-core` vía el plugin `io.spring.dependency-management` presente en [build.gradle](backend/build.gradle); solo se declara la dependencia sin número de versión.
- H2 Database también queda gestionada por el BOM de Spring Boot 3.2.5 (sin versión manual), agregada como dependencia runtime.
- La carpeta `./data` (archivo de la base H2) se crea en `backend/` al arrancar la app por primera vez.

## Detailed Changes
- `frontend/package.json`
  - Script `"client"` exactamente: `vite --host 0.0.0.0 --port 3000` (sin flags extra).
  - No modificar `"start"` ni `"test"` (ni sus pre/post hooks `preinstall`, `pretest`, `prestart`, `posttest`): deben seguir funcionando tal cual están.
  - Reemplazar `"test-frontend"` placeholder por el comando real del runner (ej. `vitest run`) para que `npm test` siga funcionando end-to-end.
  - Agregar dependencias: `react`, `react-dom`, `vite`, `@vitejs/plugin-react`, `typescript`, `@types/react`, `@types/react-dom`, y el runner de test elegido.
- `frontend/vite.config.ts` (nuevo)
  - Plugin React; `server.host = "0.0.0.0"`, `server.port = 3000`, `server.strictPort = true`, `server.allowedHosts = true` (desactiva el host check, obligatorio en este entorno).
  - Sin `server.proxy` (decisión confirmada: sin reverse proxy, se usa el mecanismo nativo del entorno).
- `frontend/tsconfig.json` y `tsconfig.node.json` (nuevos)
  - Configuración estándar TypeScript para proyecto Vite + React.
- `frontend/index.html`, `frontend/src/main.tsx`, `frontend/src/App.tsx` (nuevos)
  - Scaffold mínimo de la app React para validar que levanta en 3000.
- `frontend/src/config/api.ts` (nuevo)
  - Usa el snippet de [PROJECT_FILES_INSTRUCTIONS.md](PROJECT_FILES_INSTRUCTIONS.md) tal cual: lee `window.location.host`, hace `.replace("3000", "8080")` y arma `baseURL` con `window.location.protocol`.
- `backend/build.gradle`
  - Agregar `spring-boot-starter-data-jpa`, `com.h2database:h2` (runtime) y `org.flywaydb:flyway-core`, **sin fijar versión manual**: Spring Boot 3.2.5 las gestiona vía `io.spring.dependency-management` ya presente en el archivo.
- `backend/src/main/resources/application.properties`
  - `spring.datasource.url=jdbc:h2:file:./data/challenge;MODE=PostgreSQL`
  - `spring.datasource.driver-class-name=org.h2.Driver`
  - `spring.jpa.hibernate.ddl-auto=validate` (el esquema lo gestiona Flyway)
  - `spring.flyway.enabled=true`
- `backend/src/main/resources/db/migration/V1__init.sql` (nuevo)
  - Migración inicial vacía o con estructura base mínima, lista para que futuras iteraciones agreguen tablas de dominio.
- `backend/src/main/java/com/hackerrank/challenge/config/CorsConfig.java` (nuevo, paquete verificado `com.hackerrank.challenge`)
  - `WebMvcConfigurer` con `allowedOriginPatterns` limitado a `http://localhost:3000` + patrón del host dinámico del entorno (ej. `https://*-3000.*`, a ajustar al dominio real del entorno HackerRank), sin usar `*` abierto.
- `.gitignore`
  - Agregar `data/` (o `backend/data/`) para excluir el archivo de la base H2 generado en runtime.
  - Agregar `backend/.env` (no commitear secretos).
- Sin Docker, sin `docker-compose.yml`, sin PostgreSQL: estos elementos se eliminan del alcance del plan.

## Seguridad: backend/.env
- Alcance acotado: solo credenciales sensibles van a `.env`. CORS, puertos y URL del backend quedan tal cual en `application.properties`/código (no se tocan).
- Solo backend. El frontend no lleva `.env` (las variables `VITE_*` son públicas en el bundle, no sirven para secretos).
- `backend/.env` (nuevo, no versionado)
  - `DB_USERNAME=sa`
  - `DB_PASSWORD=`
- `backend/.env.example` (nuevo, versionado)
  - Mismas claves que `.env`, comentadas/documentadas con valores de ejemplo, sin datos reales.
- `backend/src/main/resources/application.properties`
  - Agregar `spring.config.import=optional:file:.env[.properties]` para cargar `backend/.env` si existe (optional = no falla si no está).
  - Cambiar `spring.datasource.username=${DB_USERNAME:sa}` y `spring.datasource.password=${DB_PASSWORD:}` como defaults de desarrollo.
  - Mantener `spring.datasource.url` como está (sin credenciales embebidas en la URL).
- `.gitignore`: agregar `backend/.env` (no `backend/.env.example`).
- Garantía: `npm install` + `npm start` deben funcionar sin que exista `backend/.env` (usando los defaults `sa`/vacío).

## Todo List
- [x] Verificar paquete base real del backend (`com.hackerrank.challenge`) antes de crear `CorsConfig`.
- [x] Inicializar scaffold React + TypeScript + Vite en `frontend/` (index.html, main.tsx, App.tsx, tsconfig).
- [x] Configurar `vite.config.ts`: host 0.0.0.0, port 3000, strictPort true, allowedHosts true, sin proxy.
- [x] Fijar script `"client"` en `frontend/package.json` exactamente como `vite --host 0.0.0.0 --port 3000`, sin tocar `"start"` ni `"test"`.
- [x] Crear `frontend/src/config/api.ts` con el snippet tal cual de [PROJECT_FILES_INSTRUCTIONS.md](PROJECT_FILES_INSTRUCTIONS.md).
- [x] Agregar dependencias JPA + H2 + Flyway en `backend/build.gradle` sin versiones manuales.
- [x] Configurar `application.properties` con H2 en modo archivo (`MODE=PostgreSQL`), ddl-auto=validate y Flyway habilitado.
- [x] Crear migración inicial `V1__init.sql` en `backend/src/main/resources/db/migration`.
- [x] Agregar `CorsConfig` con `allowedOriginPatterns` limitado al host del frontend + `http://localhost:3000`.
- [x] Agregar `data/` al `.gitignore` — **pendiente aplicar manualmente** (archivo read-only en contexto, cambio especificado abajo).
- [x] Verificar que `npm install` + `npm start` + `npm test` funcionan sin pasos extra (sin Docker, sin servicios externos).

- [x] Crear `backend/.env` con `DB_USERNAME`/`DB_PASSWORD` (valores de desarrollo, no versionado).
- [x] Crear `backend/.env.example` versionado, con las mismas claves documentadas/comentadas.
- [x] Agregar `spring.config.import=optional:file:.env[.properties]` y defaults `${DB_USERNAME:sa}` / `${DB_PASSWORD:}` en `application.properties`.
- [x] Agregar `backend/.env` al `.gitignore`.
- [x] Agregar a `AGENTS.md` la regla de datos sensibles en `backend/.env` + `.env.example`.
- [x] Verificar que `npm install` + `npm start` + `npm test` siguen funcionando sin que exista `backend/.env`.

## Pendiente Manual
- Agregar `data/` y `backend/.env` al final de [.gitignore](.gitignore):
  ```
  # H2 Database files
  data/

  # Secrets
  backend/.env
  ```
