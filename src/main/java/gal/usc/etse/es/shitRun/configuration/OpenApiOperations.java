package gal.usc.etse.es.shitRun.configuration;

import gal.usc.etse.es.shitRun.ratelimit.RateLimited;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.QueryParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.prepost.PreAuthorize;

@Configuration
class OpenApiOperations {
    @Bean
    OperationCustomizer accessAndLimits() {
        return (operation, method) -> {
            var access = method.getMethodAnnotation(PreAuthorize.class);
            if (access != null && !access.value().equals("permitAll()")) {
                String description = operation.getDescription() == null ? "" : operation.getDescription() + " ";
                operation.setDescription(description + "Access: " + access.value() + ".");
                if (!access.value().equals("isAnonymous()")) {
                    operation.setSecurity(List.of(new SecurityRequirement().addList("jwt")));
                    operation.getResponses().addApiResponse("401", new ApiResponse().description("Bearer authentication required"));
                }
                operation.getResponses().addApiResponse("403", new ApiResponse().description("Access denied"));
            }
            var limit = method.getMethodAnnotation(RateLimited.class);
            if (limit != null) {
                var response = new ApiResponse().description("Quota exceeded: " + limit.perMinute()
                        + " per minute and " + limit.perDay() + " per day")
                        .addHeaderObject("Retry-After", new Header().description("Seconds until retry").schema(new IntegerSchema()));
                operation.getResponses().addApiResponse("429", response);
                operation.getResponses().forEach((code, result) -> {
                    if (code.startsWith("2")) result.addHeaderObject("X-Rate-Limit-Remaining",
                            new Header().description("Remaining tokens").schema(new IntegerSchema()));
                });
            }
            return operation;
        };
    }

    @Bean
    OpenApiCustomizer deploymentContract(@Value("${auth.local-http:false}") boolean local,
            @Value("${auth.google.enabled:false}") boolean google) {
        return api -> {
            api.getComponents().getSecuritySchemes().get("refresh")
                    .setName(local ? "EnserLocalRefreshToken" : "__Secure-RefreshToken");
            // Springdoc unwraps Page<User> without carrying the controller's public view into its items.
            Schema<?> usersPage = api.getComponents().getSchemas().get("PagedModelUser");
            if (usersPage != null) {
                usersPage.getProperties().get("content").getItems().set$ref("#/components/schemas/User_Public");
            }
            if (google) {
                var start = redirect("Start Google sign-in", "302", "Redirect to Google");
                var callback = redirect("Finish Google sign-in", "303", "Redirect to /?googleAuth= with the result");
                for (String name : List.of("code", "state", "error")) {
                    callback.addParametersItem(new QueryParameter().name(name).schema(new StringSchema()));
                }
                api.path("/auth/oauth2/authorization/google", new PathItem().get(start));
                api.path("/auth/oauth2/callback/google", new PathItem().get(callback));
            }
        };
    }

    private static Operation redirect(String summary, String status, String description) {
        return new Operation().summary(summary).tags(List.of("Google authentication"))
                .responses(new ApiResponses().addApiResponse(status, new ApiResponse().description(description)
                        .addHeaderObject("Location", new Header().schema(new StringSchema()))));
    }
}
