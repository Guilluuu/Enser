package gal.usc.etse.es.shitRun.controller;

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

    @GetMapping("providers")
    public java.util.Map<String, Boolean> providers() {
        return java.util.Map.of("google", googleEnabled);
    }

    @Operation(
            summary = "Authenticate into the application",
            description = "Authenticates the user into the application and gets a JWT token in the Authorization header"
    )
    @SecurityRequirement(name = "")
    @PostMapping(
            path = "login",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    @PreAuthorize("isAnonymous()")
    @RateLimited(perMinute = 5, perDay = 100, byIp = true)
    public ResponseEntity<Void> login(@RequestBody @Validated(User.Login.class) User user) {
        return authenticated(authentication.login(user));
    }

    @PostMapping(
            path = "register",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    @PreAuthorize("isAnonymous()")
    @RateLimited(perMinute = 3, perDay = 20, byIp = true)
    public ResponseEntity<User> register(@RequestBody @Validated(User.Registration.class) User user) throws DuplicateUserException {
        User createdUser = users.create(user);

        return ResponseEntity.created(MvcUriComponentsBuilder.fromMethodName(UserController.class, "getUser", user.username()).build().toUri())
                .body(createdUser);
    }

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
