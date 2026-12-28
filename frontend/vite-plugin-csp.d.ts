import type { Plugin } from 'vite';
/**
 * Builds a strict Content-Security-Policy meta tag and injects it into
 * index.html, computed dynamically for both `vite dev` and `vite build`.
 *
 * Why a plugin instead of a static <meta> in index.html (Bloque 2.6):
 * - In dev, @vitejs/plugin-react injects an inline
 *   `<script type="module">...react-refresh preamble...</script>` into the
 *   head of every served HTML page. A CSP with `script-src 'self'` (no
 *   `unsafe-inline`) would block that inline script in the browser and
 *   break Fast Refresh / the dev server.
 * - In production build, Vite does not inject any inline script (only
 *   `<script type="module" src="/assets/...">`), so no hash is needed there.
 * - Rather than weakening the policy with `unsafe-inline` (which would
 *   apply identically to the production build, since it is the same
 *   index.html), this plugin computes the sha256 hash of whatever inline
 *   `<script>` content is present at transform time and whitelists only
 *   that exact hash in `script-src`. If there is no inline script (always
 *   the case in production build), no hash is added and `script-src`
 *   stays at `'self'` only.
 *
 * Runs with `enforce: 'post'` so it sees the HTML *after* plugin-react has
 * already injected its preamble script.
 */
export declare function cspPlugin(): Plugin;
