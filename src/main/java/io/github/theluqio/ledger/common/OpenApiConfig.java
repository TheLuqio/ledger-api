package io.github.theluqio.ledger.common;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.OAuthFlow;
import io.swagger.v3.oas.models.security.OAuthFlows;
import io.swagger.v3.oas.models.security.Scopes;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class OpenApiConfig {

    private static final String LOGIN = "keycloak";

    /** Adds the Authorize button to Swagger UI, which logs in through Keycloak. */
    @Bean
    OpenAPI ledgerOpenApi(@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer) {
        String keycloak = issuer + "/protocol/openid-connect";
        var login = new SecurityScheme().type(SecurityScheme.Type.OAUTH2)
                .flows(new OAuthFlows().authorizationCode(new OAuthFlow()
                        .authorizationUrl(keycloak + "/auth")
                        .tokenUrl(keycloak + "/token")
                        .scopes(new Scopes())));
        return new OpenAPI()
                .components(new Components().addSecuritySchemes(LOGIN, login))
                .addSecurityItem(new SecurityRequirement().addList(LOGIN))
                .info(new Info()
                .title("Ledger API")
                .version("v1")
                .description("Accounts and transfers with double-entry bookkeeping. "
                        + "Amounts are integers in minor units: 1050 means 10.50 EUR."));
    }

    /** Adds 401 and 403 to every endpoint and documents every 4xx response as problem details. */
    @Bean
    OpenApiCustomizer problemResponses() {
        return api -> {
            Schema<?> problem = new ObjectSchema()
                    .addProperty("type", new StringSchema().example("/problems/insufficient-funds"))
                    .addProperty("title", new StringSchema().example("Insufficient funds"))
                    .addProperty("status", new IntegerSchema().example(422))
                    .addProperty("detail", new StringSchema().example("What went wrong"));
            api.getComponents().addSchemas("Problem", problem);
            api.getPaths().values().stream()
                    .flatMap(path -> path.readOperations().stream())
                    .forEach(operation -> {
                        operation.getResponses().putIfAbsent("401",
                                new ApiResponse().description("Missing or invalid token"));
                        operation.getResponses().putIfAbsent("403",
                                new ApiResponse().description("Your role does not allow this"));
                    });
            api.getPaths().values().stream()
                    .flatMap(path -> path.readOperations().stream())
                    .flatMap(operation -> operation.getResponses().entrySet().stream())
                    .filter(response -> response.getKey().startsWith("4"))
                    .forEach(response -> response.getValue().setContent(new Content().addMediaType(
                            "application/problem+json",
                            new MediaType().schema(new Schema<>().$ref("#/components/schemas/Problem")))));
        };
    }
}
