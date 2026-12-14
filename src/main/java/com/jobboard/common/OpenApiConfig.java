package com.jobboard.common;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The OpenAPI description that SpringDoc builds from our controllers: /v3/api-docs (JSON) and Swagger UI
 * at /swagger-ui.html. SpringDoc finds the endpoints, parameters and records by itself; this adds what
 * it can't guess.
 * <p>
 * The security scheme makes Swagger UI show an "Authorize" button: paste the accessToken from the login
 * answer once, and every request sends it. The requirement below applies to all endpoints; the public
 * ones cancel it with an empty {@code @SecurityRequirements}, so the docs show which ones need a token.
 */
@Configuration
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";

    @Bean
    OpenAPI jobBoardOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Job Board API")
                        .version("v1")
                        .description("""
                                A job board for the EU: job seekers, companies, job postings, applications and an \
                                anonymous talent search.

                                To try a protected endpoint: log in with POST /api/v1/auth/login, press \
                                **Authorize** and paste the accessToken from the answer. In dev, the sample \
                                accounts hr@northwind.example (a company) and anna@jobseeker.example (a job seeker) \
                                have the password dev-password.""")
                        .license(new License().name("MIT").url("https://opensource.org/license/mit")))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }
}
