package gal.usc.etse.es.shitRun.controller;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import gal.usc.etse.es.shitRun.exception.DuplicateUserException;
import gal.usc.etse.es.shitRun.exception.InvalidRefreshTokenException;
import gal.usc.etse.es.shitRun.model.dto.User;
import gal.usc.etse.es.shitRun.ratelimit.RateLimited;
import gal.usc.etse.es.shitRun.service.AuthenticationService;
import gal.usc.etse.es.shitRun.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.beans.factory.annotation.Value;
import gal.usc.etse.es.shitRun.service.AuthenticationService.LoginResult;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.MvcUriComponentsBuilder;

import java.time.Duration;

@NullMarked
@RestController
@RequestMapping("auth")
@RequiredArgsConstructor
public class AuthenticationController {
    private static final String REFRESH_COOKIE_NAME = "#{${auth.local-http:false} ? 'EnserLocalRefreshToken' : '__Secure-RefreshToken'}";
    private final AuthenticationService authentication;
    private final UserService users;
    @Value(REFRESH_COOKIE_NAME)
    private String refreshCookieName = "__Secure-RefreshToken";
    @Value("#{${auth.cookie.secure:true} && !${auth.local-http:false}}")
    private boolean secureCookie = true;
    @Value("${auth.cookie.path:/}")
    private String cookiePath = "/";

    @Value("${auth.google.enabled:false}")
    private boolean googleEnabled;

    record LoginBody(String username, String email,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String password) {}
    record RegistrationBody(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 50) String username,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, format = "email") String email,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String password) {}

    @Operation(summary = "List available authentication providers")
    @GetMapping("providers")
    public java.util.Map<String, Boolean> providers() {
        return java.util.Map.of("google", googleEnabled);
    }

    @ApiResponse(responseCode = "401", description = "Invalid credentials",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "400", description = "Invalid login request",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "204", description = "Authenticated with username or email and password", content = @Content,
            headers = {@Header(name = "Authorization", description = "Bearer access token", schema = @Schema(type = "string")),
                    @Header(name = "Set-Cookie", description = "HttpOnly refresh cookie", schema = @Schema(type = "string")),
                    @Header(name = "Cache-Control", description = "no-store", schema = @Schema(type = "string"))})
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
            mediaType = "application/json", schema = @Schema(implementation = LoginBody.class)))
    @Operation(
            summary = "Authenticate into the application",
            description = "Authenticates the user into the application and gets a JWT token in the Authorization header"
    )
    @PostMapping(
            path = "login",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    @PreAuthorize("isAnonymous()")
    @RateLimited(perMinute = 5, perDay = 100, byIp = true)
    public ResponseEntity<Void> login(@RequestBody @Validated(User.Login.class) User user) {
        return authenticated(authentication.login(user));
    }

    @ApiResponse(responseCode = "409", description = "Username or email already registered",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "400", description = "Invalid registration",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
            mediaType = "application/json", schema = @Schema(implementation = RegistrationBody.class)))
    @Operation(summary = "Register with username, email and password")
    @ApiResponse(responseCode = "201", description = "Created", useReturnTypeSchema = true,
            headers = {@Header(name = "Location", description = "URI of the created resource", schema = @Schema(type = "string"))})
    @PostMapping(
            path = "register",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    @PreAuthorize("isAnonymous()")
    @RateLimited(perMinute = 3, perDay = 20, byIp = true)
    public ResponseEntity<User> register(@RequestBody @Validated(User.Registration.class) User user) throws DuplicateUserException {
        User createdUser = users.create(user);

        return ResponseEntity.created(MvcUriComponentsBuilder.fromMethodName(UserController.class, "getUser", createdUser.uuid()).build().toUri())
                .body(createdUser);
    }

    @ApiResponse(responseCode = "400", description = "Missing refresh cookie",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Invalid or expired refresh token",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @Operation(summary = "Rotate the refresh cookie and issue an access token")
    @ApiResponse(responseCode = "204", description = "Session renewed", content = @Content,
            headers = {@Header(name = "Authorization", description = "Bearer access token", schema = @Schema(type = "string")),
                    @Header(name = "Set-Cookie", description = "HttpOnly refresh cookie", schema = @Schema(type = "string")),
                    @Header(name = "Cache-Control", description = "no-store", schema = @Schema(type = "string"))})
    @SecurityRequirement(name = "refresh")
    @PostMapping("refresh")
    @PreAuthorize("permitAll()")
    public ResponseEntity<Void> refresh(@CookieValue(name = REFRESH_COOKIE_NAME) String refreshToken) {
        return authenticated(authentication.login(refreshToken));
    }

    private ResponseEntity<Void> authenticated(LoginResult login) {
        String refresh = authentication.regenerateRefreshToken(login);
        return ResponseEntity.noContent()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .headers(headers -> headers.setBearerAuth(login.accessToken()))
                .header(HttpHeaders.SET_COOKIE, refreshCookie(refresh, authentication.refreshTTL()).toString())
                .build();
    }

    ResponseCookie refreshCookie(String value, Duration age) {
        return refreshCookie(value, age, cookiePath);
    }

    private ResponseCookie refreshCookie(String value, Duration age, String path) {
        return ResponseCookie.from(refreshCookieName, value).secure(secureCookie).httpOnly(true)
                .sameSite("Strict").path(path).maxAge(age).build();
    }

    @Operation(summary = "Revoke the user session")
    @ApiResponse(responseCode = "204", description = "Session revoked and refresh cookies expired", content = @Content,
            headers = {@Header(name = "Set-Cookie", description = "HttpOnly refresh cookie", schema = @Schema(type = "string")),
                    @Header(name = "Cache-Control", description = "no-store", schema = @Schema(type = "string"))})
    @PostMapping("logout")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> logout(@RequestHeader(name = HttpHeaders.AUTHORIZATION) String token) {
        User user = authentication.parseJWT(token.substring("Bearer ".length()));
        authentication.invalidateTokens(user.uuid().toString());
        return ResponseEntity.noContent()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString(),
                        refreshCookie("", Duration.ZERO, "/auth/refresh").toString(),
                        refreshCookie("", Duration.ZERO, "/api/auth/refresh").toString())
                .build();
    }
}
