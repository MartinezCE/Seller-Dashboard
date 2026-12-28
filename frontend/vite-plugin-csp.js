var __awaiter = (this && this.__awaiter) || function (thisArg, _arguments, P, generator) {
    function adopt(value) { return value instanceof P ? value : new P(function (resolve) { resolve(value); }); }
    return new (P || (P = Promise))(function (resolve, reject) {
        function fulfilled(value) { try { step(generator.next(value)); } catch (e) { reject(e); } }
        function rejected(value) { try { step(generator["throw"](value)); } catch (e) { reject(e); } }
        function step(result) { result.done ? resolve(result.value) : adopt(result.value).then(fulfilled, rejected); }
        step((generator = generator.apply(thisArg, _arguments || [])).next());
    });
};
var __generator = (this && this.__generator) || function (thisArg, body) {
    var _ = { label: 0, sent: function() { if (t[0] & 1) throw t[1]; return t[1]; }, trys: [], ops: [] }, f, y, t, g = Object.create((typeof Iterator === "function" ? Iterator : Object).prototype);
    return g.next = verb(0), g["throw"] = verb(1), g["return"] = verb(2), typeof Symbol === "function" && (g[Symbol.iterator] = function() { return this; }), g;
    function verb(n) { return function (v) { return step([n, v]); }; }
    function step(op) {
        if (f) throw new TypeError("Generator is already executing.");
        while (g && (g = 0, op[0] && (_ = 0)), _) try {
            if (f = 1, y && (t = op[0] & 2 ? y["return"] : op[0] ? y["throw"] || ((t = y["return"]) && t.call(y), 0) : y.next) && !(t = t.call(y, op[1])).done) return t;
            if (y = 0, t) op = [op[0] & 2, t.value];
            switch (op[0]) {
                case 0: case 1: t = op; break;
                case 4: _.label++; return { value: op[1], done: false };
                case 5: _.label++; y = op[1]; op = [0]; continue;
                case 7: op = _.ops.pop(); _.trys.pop(); continue;
                default:
                    if (!(t = _.trys, t = t.length > 0 && t[t.length - 1]) && (op[0] === 6 || op[0] === 2)) { _ = 0; continue; }
                    if (op[0] === 3 && (!t || (op[1] > t[0] && op[1] < t[3]))) { _.label = op[1]; break; }
                    if (op[0] === 6 && _.label < t[1]) { _.label = t[1]; t = op; break; }
                    if (t && _.label < t[2]) { _.label = t[2]; _.ops.push(op); break; }
                    if (t[2]) _.ops.pop();
                    _.trys.pop(); continue;
            }
            op = body.call(thisArg, _);
        } catch (e) { op = [6, e]; y = 0; } finally { f = t = 0; }
        if (op[0] & 5) throw op[1]; return { value: op[0] ? op[1] : void 0, done: true };
    }
};
var __spreadArray = (this && this.__spreadArray) || function (to, from, pack) {
    if (pack || arguments.length === 2) for (var i = 0, l = from.length, ar; i < l; i++) {
        if (ar || !(i in from)) {
            if (!ar) ar = Array.prototype.slice.call(from, 0, i);
            ar[i] = from[i];
        }
    }
    return to.concat(ar || Array.prototype.slice.call(from));
};
// Avoids depending on `@types/node` (not in the approved stack): hashes are
// computed with the Web Crypto API (`crypto.subtle`), available both in the
// Vite/Node dev process (Node 18+ exposes `globalThis.crypto`) and in any
// browser, instead of Node's `node:crypto` module.
function sha256Base64(text) {
    return __awaiter(this, void 0, void 0, function () {
        var data, digest, bytes, binary, _i, bytes_1, byte;
        return __generator(this, function (_a) {
            switch (_a.label) {
                case 0:
                    data = new TextEncoder().encode(text);
                    return [4 /*yield*/, globalThis.crypto.subtle.digest('SHA-256', data)];
                case 1:
                    digest = _a.sent();
                    bytes = Array.from(new Uint8Array(digest));
                    binary = '';
                    for (_i = 0, bytes_1 = bytes; _i < bytes_1.length; _i++) {
                        byte = bytes_1[_i];
                        binary += String.fromCharCode(byte);
                    }
                    return [2 /*return*/, btoa(binary)];
            }
        });
    });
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
export function cspPlugin() {
    return {
        name: 'seller-dashboard-csp',
        enforce: 'post',
        transformIndexHtml: function (html) {
            return __awaiter(this, void 0, void 0, function () {
                var htmlWithoutComments, inlineScriptHashes, scriptTagPattern, matches, _i, matches_1, match, attributes, content, hash, scriptSrc, csp, metaTag;
                return __generator(this, function (_a) {
                    switch (_a.label) {
                        case 0:
                            htmlWithoutComments = html.replace(/<!--[\s\S]*?-->/g, '');
                            inlineScriptHashes = [];
                            scriptTagPattern = /<script\b([^>]*)>([\s\S]*?)<\/script>/gi;
                            matches = Array.from(htmlWithoutComments.matchAll(scriptTagPattern));
                            _i = 0, matches_1 = matches;
                            _a.label = 1;
                        case 1:
                            if (!(_i < matches_1.length)) return [3 /*break*/, 4];
                            match = matches_1[_i];
                            attributes = match[1];
                            content = match[2];
                            if (/\bsrc\s*=/.test(attributes))
                                return [3 /*break*/, 3]; // external script, no inline content to hash
                            if (content.trim().length === 0)
                                return [3 /*break*/, 3];
                            return [4 /*yield*/, sha256Base64(content)];
                        case 2:
                            hash = _a.sent();
                            inlineScriptHashes.push("'sha256-".concat(hash, "'"));
                            _a.label = 3;
                        case 3:
                            _i++;
                            return [3 /*break*/, 1];
                        case 4:
                            scriptSrc = __spreadArray(["'self'"], inlineScriptHashes, true).join(' ');
                            csp = [
                                "script-src ".concat(scriptSrc),
                                "img-src 'self' data:",
                                "font-src 'self'",
                                // Backend lives on the same host with port 8080 (or localhost:8080
                                // in local dev), plus Vite's HMR websocket in dev.
                                "connect-src 'self' https: http://localhost:8080 ws: wss:",
                                "worker-src 'self' blob:",
                                "object-src 'none'",
                                "frame-ancestors 'none'",
                                "base-uri 'self'",
                                "form-action 'self'",
                            ].join('; ');
                            metaTag = "<meta http-equiv=\"Content-Security-Policy\" content=\"".concat(csp, "\">");
                            if (html.includes('http-equiv="Content-Security-Policy"')) {
                                return [2 /*return*/, html.replace(/<meta\s+http-equiv="Content-Security-Policy"[^>]*>/i, metaTag)];
                            }
                            return [2 /*return*/, html.replace('</head>', "    ".concat(metaTag, "\n  </head>"))];
                    }
                });
            });
        },
    };
}
