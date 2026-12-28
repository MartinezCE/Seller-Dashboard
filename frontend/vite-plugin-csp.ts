import type { Plugin } from 'vite'

// Avoids depending on `@types/node` (not in the approved stack): hashes are
// computed with the Web Crypto API (`crypto.subtle`), available both in the
// Vite/Node dev process (Node 18+ exposes `globalThis.crypto`) and in any
// browser, instead of Node's `node:crypto` module.
async function sha256Base64(text: string): Promise<string> {
  const data = new TextEncoder().encode(text)
  const digest = await globalThis.crypto.subtle.digest('SHA-256', data)
  const bytes = Array.from(new Uint8Array(digest))
  let binary = ''
  for (const byte of bytes) {
    binary += String.fromCharCode(byte)
  }
  return btoa(binary)
}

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
export function cspPlugin(): Plugin {
  return {
    name: 'seller-dashboard-csp',
    enforce: 'post',
    async transformIndexHtml(html) {
      // Strip HTML comments first: this file's own <!-- ... --> docs mention
      // words like `<meta>`/`<script>` with quotes that would otherwise
      // confuse the simple regex-based tag matching below.
      const htmlWithoutComments = html.replace(/<!--[\s\S]*?-->/g, '')

      const inlineScriptHashes: string[] = []
      const scriptTagPattern = /<script\b([^>]*)>([\s\S]*?)<\/script>/gi

      const matches = Array.from(htmlWithoutComments.matchAll(scriptTagPattern))
      for (const match of matches) {
        const attributes = match[1]
        const content = match[2]
        if (/\bsrc\s*=/.test(attributes)) continue // external script, no inline content to hash
        if (content.trim().length === 0) continue
        const hash = await sha256Base64(content)
        inlineScriptHashes.push(`'sha256-${hash}'`)
      }

      const scriptSrc = ["'self'", ...inlineScriptHashes].join(' ')

      // No `default-src` / `style-src` directive on purpose (see
      // docs/adr/0002-csp-sin-style-src.md): this CSP only locks down
      // scripts (plus worker-src/object-src/base-uri/form-action), the same
      // in dev and in the production build. Styles are left unrestricted
      // because Vite's dev server injects Tailwind's CSS via a JS-created
      // <style> element for HMR, which CSP's style-src always treats as
      // "inline" regardless of how it was created — restricting it would
      // require either `unsafe-inline` (defeating the point of style-src)
      // or a dynamic per-reload hash/nonce that HMR updates would
      // immediately invalidate. Omitting the directive entirely (instead of
      // falling back to a restrictive `default-src`) keeps the policy
      // identical between dev and the production build, which only emits
      // an external `<link rel="stylesheet">` and would have been safe
      // under a strict style-src — the omission is deliberate even though
      // prod alone could be stricter.
      const csp = [
        `script-src ${scriptSrc}`,
        `img-src 'self' data:`,
        `font-src 'self'`,
        // Backend lives on the same host with port 8080 (or localhost:8080
        // in local dev), plus Vite's HMR websocket in dev.
        `connect-src 'self' https: http://localhost:8080 ws: wss:`,
        `worker-src 'self' blob:`,
        `object-src 'none'`,
        `frame-ancestors 'none'`,
        `base-uri 'self'`,
        `form-action 'self'`,
      ].join('; ')

      const metaTag = `<meta http-equiv="Content-Security-Policy" content="${csp}">`

      if (html.includes('http-equiv="Content-Security-Policy"')) {
        return html.replace(
          /<meta\s+http-equiv="Content-Security-Policy"[^>]*>/i,
          metaTag,
        )
      }

      return html.replace('</head>', `    ${metaTag}\n  </head>`)
    },
  }
}
