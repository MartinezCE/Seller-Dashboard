# ADR 0002: CSP restrictiva sin `default-src` ni `style-src`

## Estado

Aceptado (Bloque 2.6).

## Contexto

Se agrega una Content-Security-Policy (CSP) al frontend para mitigar XSS,
reforzando la regla ya vigente de nunca usar `dangerouslySetInnerHTML` con
texto de compradores (entrada no confiable). La CSP se sirve como meta tag en
`index.html`, inyectada dinámicamente por un plugin de Vite
(`frontend/vite-plugin-csp.ts`) para que la misma política aplique tanto a
`npm start` (dev server) como al build de producción (`npm run build`,
servido por Spring/Docker), sin duplicar configuración ni tocar el backend.

Al definir `script-src`, surgió un conflicto con el dev server:

- **Scripts**: `@vitejs/plugin-react` inyecta en dev un único
  `<script type="module">` inline (el preámbulo de React Refresh). Esto sí se
  puede resolver sin `unsafe-inline`: el plugin calcula el hash `sha256` exacto
  de ese script en cada `transformIndexHtml` y lo agrega a `script-src`. En
  producción no hay scripts inline (solo `<script src="/assets/...">`), así
  que `script-src 'self'` queda estricto sin hashes.
- **Estilos**: en dev, Vite inyecta el CSS de Tailwind vía un `<style>`
  creado por JavaScript (`document.createElement('style')` +
  `textContent`) para habilitar HMR. CSP trata cualquier `<style>` como
  "inline" sin importar cómo fue creado en el DOM — no hay forma de
  whitelistear ese contenido con un hash fijo, porque cambia en cada guardado
  de archivo (HMR). Las únicas opciones para `style-src` eran: (a)
  `'unsafe-inline'`, que anula la protección que se buscaba agregar, o (b) un
  nonce regenerado en cada actualización de HMR, inviable porque el meta tag
  ya está en el DOM y no se re-emite por cada hot update.

## Decisión

La CSP generada **no declara `style-src` ni `default-src`**. Se restringen
únicamente: `script-src` (con los hashes descritos arriba), `img-src`,
`font-src`, `connect-src`, `worker-src`, `object-src`, `frame-ancestors`,
`base-uri` y `form-action`. Sin `default-src`, la ausencia de `style-src`
dentro dentro de la lista deja los estilos (inline o externos) sin ninguna
restricción de CSP, en vez de caer en un `default-src` restrictivo.

## Motivos

- **Misma política en dev y producción**: es un requisito explícito que el
  comportamiento de la CSP no dependa del modo (`vite dev` vs `vite build`).
  Como el build de producción *sí* podría tener `style-src 'self'` estricto
  (su CSS es un `<link rel="stylesheet">` externo, sin nada inline), pero el
  dev server nunca podría cumplir esa misma regla sin `unsafe-inline`, se
  decide omitir la directiva por completo en ambos entornos antes que tener
  una política más floja en dev y más estricta en producción.
- **Dónde está el riesgo real**: el vector de XSS que esta CSP busca mitigar
  es ejecución de **scripts** no confiables (ej. si algún día se introdujera
  por error un `dangerouslySetInnerHTML` con texto de comprador). Un atacante
  que solo pueda inyectar CSS tiene un impacto mucho más acotado
  (manipulación visual, filtrado de datos vía selectores CSS en escenarios
  muy específicos) que ejecutar JavaScript arbitrario.
- **`script-src` sigue siendo la defensa principal**: al quedar en `'self'`
  (más el hash puntual del preámbulo de dev), ningún script inline ni de
  origen externo puede ejecutarse, que es la mitigación central contra XSS.

## Trade-offs aceptados

- Los estilos (inline o no) no están restringidos por CSP; se confía en que
  no hay (ni debe haber) inyección de CSS controlada por el usuario en la
  aplicación.
- Si en el futuro se elimina la dependencia de Tailwind vía `@tailwindcss/vite`
  en dev (ej. un cambio de herramienta de build), se puede revisar agregar
  `style-src 'self'` sin reabrir este trade-off.

## Consecuencias

- `frontend/vite-plugin-csp.ts` es la única fuente de la CSP; no agregar un
  `<meta http-equiv="Content-Security-Policy">` a mano en `index.html`.
- Validado manualmente: `npm run build` y el dev server (`vite --host
  0.0.0.0`) sirven `index.html` con la CSP generada, sin bloquear el
  preámbulo de React Refresh en dev ni los módulos/estilos de la app.
