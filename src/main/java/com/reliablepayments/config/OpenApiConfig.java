package com.reliablepayments.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI reliablePaymentsOpenAPI() {
        final String scheme = "bearerAuth";
        return new OpenAPI()
                .info(new Info()
                        .title("Reliable Payments API")
                        .version("1.0.0")
                        .description("""
                                Payments API with idempotent creation, an explicit payment state machine
                                over a normalized PostgreSQL schema with optimistic locking, merchant-scoped
                                bearer authentication, Redis-backed rate limiting, and signed webhook
                                deliveries with retries.

                                Authenticate with `Authorization: Bearer <token>`. Mutating requests accept
                                an `Idempotency-Key` header (required on payment creation)."""))
                .components(new Components().addSecuritySchemes(scheme,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .description("Merchant-scoped API token")))
                .addSecurityItem(new SecurityRequirement().addList(scheme));
    }
}
