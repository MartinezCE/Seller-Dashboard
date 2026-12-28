package com.hackerrank.challenge.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI setup: bearer JWT security scheme so protected endpoints can be
 * exercised from Swagger UI. Public and toggleable via SWAGGER_ENABLED.
 *
 * The server URL is relative ("/") so Swagger UI calls the same origin the
 * page was served from: springdoc would otherwise generate the internal
 * hostname, unreachable from the browser in proxied environments.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI sellerDashboardOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Seller Dashboard API")
                        .description("Login, orders, buyer questions, notifications and metrics for sellers.")
                        .version("0.0.1"))
                .servers(List.of(new Server().url("/")))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
