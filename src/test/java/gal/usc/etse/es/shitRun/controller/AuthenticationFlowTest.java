package gal.usc.etse.es.shitRun.controller;

import gal.usc.etse.es.shitRun.configuration.SecurityConfiguration;
import gal.usc.etse.es.shitRun.configuration.WebMvcConfig;
import gal.usc.etse.es.shitRun.filter.JWTFilter;
import gal.usc.etse.es.shitRun.model.dto.User;
import gal.usc.etse.es.shitRun.ratelimit.RateLimitingInterceptor;
import gal.usc.etse.es.shitRun.ratelimit.RateLimitingService;
import gal.usc.etse.es.shitRun.service.*;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.matchesPattern;

class AuthenticationFlowTest {
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private AuthenticationService auth;
    private final User user = new User(UUID.randomUUID(), "alice", "hash-test-only", "alice@example.test", 0, 0, null, Set.of("USER"));
    @BeforeEach void setup() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Config.class);
        context.refresh();
        mvc = webAppContextSetup(context).apply(springSecurity()).build();
        auth = context.getBean(AuthenticationService.class);
        var result = new AuthenticationService.LoginResult(user, "access-test-only", "0");
        when(auth.login(any(User.class))).thenReturn(result);
        when(auth.login("refresh-test-only")).thenReturn(result);
        when(auth.regenerateRefreshToken(result)).thenReturn("rotated-test-only");
        when(auth.refreshTTL()).thenReturn(Duration.ofDays(7));
        when(auth.parseJWT("access-test-only")).thenReturn(user);
        when(auth.parseJWT("expired-test-only")).thenThrow(new JwtException("internal secret"));
    }
    @AfterEach void close() { context.close(); }
    @Test void loginKeepsHeadersAndSecureCookieContract() throws Exception {
        mvc.perform(post("/auth/login").contentType("application/json").content("{\"username\":\"alice\",\"password\":\"test-only\"}"))
                .andExpect(status().isNoContent()).andExpect(header().string("Authorization", "Bearer access-test-only"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Set-Cookie", allOf(containsString("HttpOnly"), containsString("Secure"), containsString("SameSite=Strict"), containsString("Path=/;"))));
    }
    @Test void refreshWorksWithoutAccessTokenAndIgnoresExpiredBearer() throws Exception {
        mvc.perform(post("/auth/refresh").header("Authorization", "Bearer expired-test-only")
                        .cookie(new Cookie("__Secure-RefreshToken", "refresh-test-only")))
                .andExpect(status().isNoContent()).andExpect(header().string("Authorization", "Bearer access-test-only"));
        verify(auth, never()).parseJWT("expired-test-only");
    }
    @Test void filterFailuresAndAnonymousRequestsUseCentralizedUnauthorizedProblems() throws Exception {
        mvc.perform(get("/protected").header("Authorization", "Bearer expired-test-only"))
                .andExpect(status().isUnauthorized()).andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.status").value(401)).andExpect(content().string(not(containsString("internal secret"))));
        mvc.perform(get("/protected")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
    }
    @Test void logoutRevokesAndDeletesCurrentAndLegacyCookies() throws Exception {
        mvc.perform(post("/auth/logout").header("Authorization", "Bearer access-test-only"))
                .andExpect(status().isNoContent())
                .andExpect(header().stringValues("Set-Cookie", everyItem(containsString("Max-Age=0"))));
        verify(auth).invalidateTokens(user.uuid().toString());
    }
    @Test void registerNeverSerializesPasswordAndRejectsInvalidCredentials() throws Exception {
        when(context.getBean(UserService.class).create(any())).thenReturn(user);
        mvc.perform(post("/auth/register").contentType("application/json")
                        .content("{\"username\":\"alice\",\"password\":\"test-only\",\"email\":\"alice@example.test\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/users/" + user.uuid()))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(content().string(not(containsString("hash-test-only"))));
        mvc.perform(post("/auth/register").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test void authLimitsArePerSocketAddressAndOperation() throws Exception {
        String credentials = """
                {"username":"alice","password":"test-only","email":"alice@example.test"}
                """;
        for (int remaining = 4; remaining >= 0; remaining--) {
            mvc.perform(post("/auth/login").contentType("application/json").content(credentials))
                    .andExpect(status().isNoContent())
                    .andExpect(header().string("X-Rate-Limit-Remaining", Integer.toString(remaining)));
        }
        mvc.perform(post("/auth/login").contentType("application/json").content(credentials)
                        .header("X-Forwarded-For", "192.0.2.12").header("Forwarded", "for=192.0.2.12"))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(header().string("Retry-After", matchesPattern("[1-9][0-9]*")))
                .andExpect(header().doesNotExist("X-Rate-Limit-Remaining"));
        mvc.perform(post("/auth/login").contentType("application/json").content(credentials)
                        .with(request -> { request.setRemoteAddr("192.0.2.12"); return request; }))
                .andExpect(status().isNoContent())
                .andExpect(header().string("X-Rate-Limit-Remaining", "4"));
        verify(auth, times(6)).login(any(User.class));

        when(context.getBean(UserService.class).create(any())).thenReturn(user);
        for (int remaining = 2; remaining >= 0; remaining--) {
            mvc.perform(post("/auth/register").contentType("application/json").content(credentials))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("X-Rate-Limit-Remaining", Integer.toString(remaining)));
        }
        mvc.perform(post("/auth/register").contentType("application/json").content(credentials))
                .andExpect(status().isTooManyRequests());
    }

    @Configuration @EnableWebMvc @EnableWebSecurity
    @Import({SecurityConfiguration.class, WebMvcConfig.class, RateLimitingInterceptor.class, RateLimitingService.class,
            AuthenticationController.class, ErrorController.class, Protected.class})
    static class Config {
        @Bean static ApplicationConversionService conversionService() { return new ApplicationConversionService(); }
        @Bean AuthenticationService authentication() {
            var service = mock(AuthenticationService.class);
            when(service.loadRoleHierarchy()).thenReturn(RoleHierarchyImpl.fromHierarchy("ROLE_ADMIN > ROLE_USER"));
            return service;
        }
        @Bean UserService users() { return mock(UserService.class); }
        @Bean JWTFilter filter(AuthenticationService service, @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
            return new JWTFilter(service, errors);
        }
    }
    @RestController static class Protected {
        @GetMapping("/protected") @PreAuthorize("hasRole('USER')") public String get() { return "ok"; }
    }
}
