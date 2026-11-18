package gal.usc.etse.es.shitRun.configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.security.SecuritySchemes;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

@Configuration
@SecuritySchemes({
        @SecurityScheme(name = "jwt", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT"),
        @SecurityScheme(name = "refresh", type = SecuritySchemeType.APIKEY, in = SecuritySchemeIn.COOKIE,
                paramName = "__Secure-RefreshToken")
})
@OpenAPIDefinition(info = @Info(title = "EnSer", version = "0.1.0",
        description = "Public toilets, reviews, images and achievements"),
        servers = @Server(url = "/", description = "Current backend"),
        security = @SecurityRequirement(name = "jwt"))
public class OASConfiguration {}
