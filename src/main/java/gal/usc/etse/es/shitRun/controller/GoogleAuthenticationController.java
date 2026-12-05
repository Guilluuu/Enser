package gal.usc.etse.es.shitRun.controller;

import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.ratelimit.RateLimited;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import gal.usc.etse.es.shitRun.service.AuthenticationService;
import gal.usc.etse.es.shitRun.service.GoogleAccounts;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.io.Serializable;
import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/auth/oauth2/google/signup")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "auth.google.enabled", havingValue = "true")
public class GoogleAuthenticationController {
    private static final String PENDING = "googleSignup";
    private final UserRepository users;
    private final GoogleAccounts accounts;
    private final AuthenticationService authentication;
    private final AuthenticationController localAuth;

    private record Pending(String subject, String email, Instant expiresAt) implements Serializable {}
    record SignupState(String status, String csrfToken, String csrfHeader) {}
    record SignupError(String code) {}
    public record Signup(@NotBlank @Size(max = 50) String username) {}

    public void googleSuccess(HttpServletRequest request, HttpServletResponse response, Authentication principal) {
        try {
            if (!(principal.getPrincipal() instanceof OidcUser user) || user.getSubject() == null
                    || user.getSubject().isBlank()) {
                finish(request, response, "error");
                return;
            }
            var existing = users.findByGoogleSubject(user.getSubject());
            if (existing.isPresent()) {
                establishSession(existing.get(), response);
                finish(request, response, "success");
                return;
            }
            var email = user.getIdToken().getEmail();
            if (!Boolean.TRUE.equals(user.getIdToken().getEmailVerified()) || email == null
                    || email.isBlank() || email.length() > 255) {
                finish(request, response, "error");
            } else if (users.existsByEmailIgnoreCase(email)) {
                finish(request, response, "email_in_use");
            } else {
                clear(request);
                request.getSession().setAttribute(PENDING, new Pending(user.getSubject(), email,
                        Instant.now().plusSeconds(600)));
                redirect(response, "signup");
            }
        } catch (DataAccessException failure) {
            finish(request, response, "error");
        }
    }

    public void googleFailure(HttpServletRequest request, HttpServletResponse response, Exception failure) {
        boolean cancelled = failure instanceof OAuth2AuthenticationException oauth
                && "access_denied".equals(oauth.getError().getErrorCode());
        finish(request, response, cancelled ? "cancelled" : "error");
    }

    @Operation(summary = "Read pending signup and CSRF header name and token")
    @ApiResponse(responseCode = "410", description = "Signup expired",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = SignupError.class)))
    @ApiResponse(responseCode = "200", description = "Pending signup",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = SignupState.class)))
    @GetMapping
    public ResponseEntity<?> signupState(HttpServletRequest request, @Parameter(hidden = true) CsrfToken csrf) {
        if (pending(request) == null) {
            return problem(410, "expired");
        }
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(Map.of("status", "pending", "csrfToken", csrf.getToken(), "csrfHeader", csrf.getHeaderName()));
    }

    @Parameter(name = "X-CSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Token from GET signup, sent with the same Google session cookie")
    @Operation(summary = "Complete pending signup using the session cookie and CSRF header")
    @ApiResponse(responseCode = "204", description = "Signup completed", content = @Content,
            headers = {@Header(name = "Set-Cookie", description = "HttpOnly refresh cookie", schema = @Schema(type = "string")),
                    @Header(name = "Cache-Control", description = "no-store", schema = @Schema(type = "string"))})
    @ApiResponse(responseCode = "403", description = "Invalid CSRF token", content = @Content)
    @ApiResponse(responseCode = "410", description = "Signup expired",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = SignupError.class)))
    @ApiResponse(responseCode = "409", description = "Email or username already registered",
            content = @Content(mediaType = "application/json", schema = @Schema(implementation = SignupError.class)))
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @RateLimited(perMinute = 10, perDay = 100, byIp = true)
    public ResponseEntity<?> signup(HttpServletRequest request, HttpServletResponse response,
            @Valid @RequestBody Signup signup) {
        Pending pending = pending(request);
        if (pending == null) {
            return problem(410, "expired");
        }
        var username = signup.username().strip();
        User created;
        try {
            created = accounts.create(pending.subject(), pending.email(), username);
        } catch (GoogleAccounts.Conflict conflict) {
            if ("email_in_use".equals(conflict.getMessage())) {
                clear(request);
            }
            return problem(409, conflict.getMessage());
        } catch (DataIntegrityViolationException conflict) {
            // The insert ran in a separate transaction, so these reads see the winning insert.
            if (users.findByGoogleSubject(pending.subject()).isPresent()
                    || users.existsByEmailIgnoreCase(pending.email())) {
                clear(request);
                return problem(409, "email_in_use");
            }
            if (users.findByUsername(username).isPresent()) {
                return problem(409, "username_taken");
            }
            throw conflict;
        }
        clear(request);
        establishSession(created, response);
        return ResponseEntity.noContent().header(HttpHeaders.CACHE_CONTROL, "no-store").build();
    }

    @Parameter(name = "X-CSRF-TOKEN", in = ParameterIn.HEADER, required = true, description = "Token from GET signup, sent with the same Google session cookie")
    @Operation(summary = "Cancel pending signup using the session cookie and CSRF header")
    @ApiResponse(responseCode = "204", description = "Signup cancelled", content = @Content)
    @ApiResponse(responseCode = "403", description = "Invalid CSRF token", content = @Content)
    @DeleteMapping
    public ResponseEntity<Void> cancel(HttpServletRequest request) {
        clear(request);
        return ResponseEntity.noContent().build();
    }

    private void establishSession(User user, HttpServletResponse response) {
        String refresh = authentication.regenerateRefreshToken(authentication.startSession(user));
        response.addHeader(HttpHeaders.SET_COOKIE, localAuth.refreshCookie(refresh, authentication.refreshTTL()).toString());
    }

    private static ResponseEntity<Map<String, String>> problem(int status, String code) {
        return ResponseEntity.status(status).header(HttpHeaders.CACHE_CONTROL, "no-store").body(Map.of("code", code));
    }

    private static Pending pending(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(PENDING) instanceof Pending pending) {
            if (pending.expiresAt().isAfter(Instant.now())) {
                return pending;
            }
            session.invalidate();
        }
        return null;
    }

    private static void clear(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    private static void finish(HttpServletRequest request, HttpServletResponse response, String result) {
        clear(request);
        redirect(response, result);
    }

    private static void redirect(HttpServletResponse response, String result) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader(HttpHeaders.LOCATION, "/?googleAuth=" + result);
        response.setStatus(303);
    }
}
