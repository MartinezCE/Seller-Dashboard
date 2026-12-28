# ADR 0001: Token JWT en `sessionStorage` (no cookies)

## Estado

Aceptado (Hito 2).

## Contexto

El login devuelve un JWT HS256 con expiración de 1 hora. El frontend (SPA en otro
origen, `*-3000.hrcdn.net` contra la API en `*-8080.hrcdn.net`) necesita guardar
ese token y enviarlo en cada request a `/api/**`. Las opciones son:

1. **Cookie `HttpOnly` + `Secure` + `SameSite`**: el navegador la envía solo;
   no la lee JavaScript.
2. **`sessionStorage`**: el token lo guarda y lo adjunta el propio JavaScript
   (`Authorization: Bearer ...`).
3. **`localStorage`**: igual que sessionStorage pero persiste entre pestañas y
   cierres del navegador.

## Decisión

Se guarda el JWT en **`sessionStorage`** y se envía como header
`Authorization: Bearer <token>`.

## Motivos

- **Cross-origin sin fricción**: la API y el frontend viven en subdominios
  distintos del entorno (`*-3000.hrcdn.net` vs `*-8080.hrcdn.net`). Con cookies
  habría que configurar `SameSite=None; Secure` y credenciales CORS
  (`Access-Control-Allow-Credentials` y nunca `*` como origen), más frágil en
  este entorno proxied.
- **CSRF**: al no viajar en cookie automática, no hace falta protección CSRF
  para la API (stateless, solo header `Authorization`).
- **Simplicidad**: el backend queda 100% stateless (resource server con JWT),
  sin manejo de cookies ni sesiones.

## Trade-offs aceptados

- **XSS**: un script inyectado podría leer `sessionStorage`. Se mitiga con:
  escape de todo texto de compradores al renderizar (nunca
  `dangerouslySetInnerHTML`), CSP restrictiva (Bloque 2.6, frontend), y
  expiración corta del token (1 hora).
- **Pérdida al cerrar la pestaña**: aceptable para este caso de uso; un nuevo
  login es barato (usuarios demo).

## Sin refresh token

No se implementa refresh token, y es consecuencia directa de esta decisión.
Un refresh token dura mucho más que el access token (días o semanas), así que
necesita un almacenamiento que JavaScript no pueda leer:

- **Guardarlo en `sessionStorage`** anularía la mitigación principal contra
  XSS. Un script inyectado se llevaría una credencial de larga duración en
  lugar de un token que vence en 1 hora.
- **Guardarlo en una cookie `HttpOnly`** volvería a traer lo que esta decisión
  evita: cookies cross-origin con `SameSite=None; Secure`, credenciales CORS y
  protección CSRF para el endpoint de refresh.

Con el token de 1 hora, cuando vence la sesión el usuario vuelve a loguearse.
Para este caso de uso es aceptable.

Si en producción hace falta mantener sesiones largas, el camino sería un
refresh token en cookie `HttpOnly` acotada al path `/api/auth`, con rotación
en cada uso y revocación en el servidor. El access token seguiría en memoria
o en `sessionStorage`.

## Consecuencias

- Un `401` en cualquier request redirige al login (frontend, Bloque 2).
- Al vencer el token (1 hora) no hay renovación silenciosa: el `401` lleva al
  login y el usuario se vuelve a autenticar.
- El CORS explícito debe permitir el header `Authorization` y también aplicarse
  a las respuestas `401/403` que genera Spring Security, para que el navegador
  pueda leer el error (resuelto en `SecurityConfig` con un
  `CorsConfigurationSource` explícito).