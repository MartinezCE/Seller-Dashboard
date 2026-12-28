package com.hackerrank.challenge.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves index.html for internal frontend routes (e.g. /orders/123) reloaded
 * directly in the browser, so React Router can take over client-side.
 *
 * The mapping deliberately excludes any path containing a dot (static assets
 * like /assets/app.js, /favicon.ico) and any path starting with the reserved
 * prefixes below, which are handled by their own controllers/filters and must
 * keep returning their normal status codes (401 for /api/** without a token,
 * 404 for unknown /api/** resources, etc.) instead of index.html.
 *
 * Reserved prefixes, never forwarded here: /api, /actuator, /swagger-ui,
 * /v3/api-docs, /assets. The root path ("/") is already served by Spring
 * Boot's static welcome page and is not matched by this controller either.
 */
@Controller
public class SpaFallbackController {

  @GetMapping({
      "/{path:^(?!api|actuator|swagger-ui|v3|assets)[^\\.]*}",
      "/{path:^(?!api|actuator|swagger-ui|v3|assets)[^\\.]*}/**"
  })
  public String forwardToIndex() {
    return "forward:/index.html";
  }
}
