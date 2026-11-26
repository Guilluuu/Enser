package gal.usc.etse.es.shitRun.configuration;

import gal.usc.etse.es.shitRun.controller.GoogleAuthenticationController;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.session.data.redis.config.annotation.web.http.EnableRedisHttpSession;
import org.springframework.session.web.http.DefaultCookieSerializer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;

@Configuration
@EnableRedisHttpSession(maxInactiveIntervalInSeconds = 600, redisNamespace = "enser:google")
@ConditionalOnProperty(name = "auth.google.enabled", havingValue = "true")
public class GoogleSecurityConfiguration {
    private static final String CALLBACK_PATH = "/auth/oauth2/callback/google";
    private static final URI LOCAL_CALLBACK = URI.create("http://localhost:18080" + CALLBACK_PATH);

    @Bean
    InMemoryClientRegistrationRepository googleClients(
            @Value("${auth.google.client-id}") String id,
            @Value("${auth.google.client-secret}") String secret,
            @Value("${auth.google.redirect-uri}") URI callback,
            @Value("${auth.local-http:false}") boolean localHttp) {
        boolean validCallback = localHttp ? LOCAL_CALLBACK.equals(callback)
                : "https".equals(callback.getScheme()) && callback.getHost() != null
                && callback.getUserInfo() == null && callback.getQuery() == null && callback.getFragment() == null
                && (CALLBACK_PATH.equals(callback.getPath()) || ("/api" + CALLBACK_PATH).equals(callback.getPath()));
        if (id.isBlank() || secret.isBlank() || !validCallback) {
            throw new IllegalArgumentException("Invalid Google OAuth client configuration");
        }
        return new InMemoryClientRegistrationRepository(CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(id).clientSecret(secret).redirectUri(callback.toString()).scope("openid", "email")
                .clientSettings(ClientRegistration.ClientSettings.builder().requireProofKey(true).build()).build());
    }

    @Bean
    DefaultCookieSerializer googleSessionCookie(InMemoryClientRegistrationRepository clients) {
        var callback = URI.create(clients.findByRegistrationId("google").getRedirectUri());
        boolean secure = "https".equals(callback.getScheme());
        var cookie = new DefaultCookieSerializer();
        cookie.setCookieName(secure ? "__Secure-EnserGoogle" : "EnserLocalGoogle");
        cookie.setCookiePath(callback.getPath().startsWith("/api/") ? "/api/auth/oauth2" : "/auth/oauth2");
        cookie.setUseSecureCookie(secure);
        cookie.setUseHttpOnlyCookie(true);
        cookie.setSameSite("Lax");
        return cookie;
    }

    @Bean
    @Order(1)
    SecurityFilterChain googleSecurity(HttpSecurity http, InMemoryClientRegistrationRepository clients,
            GoogleAuthenticationController controller) {
        return http.securityMatcher("/auth/oauth2/**")
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .securityContext(context -> context.securityContextRepository(new NullSecurityContextRepository()))
                .requestCache(AbstractHttpConfigurer::disable)
                .csrf(csrf -> csrf.csrfTokenRepository(new HttpSessionCsrfTokenRepository()))
                .headers(headers -> headers.referrerPolicy(policy -> policy.policy(
                        org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .oauth2Login(oauth -> oauth.clientRegistrationRepository(clients)
                        .authorizedClientRepository(new DiscardGoogleTokens())
                        .authorizationEndpoint(endpoint -> endpoint.baseUri("/auth/oauth2/authorization"))
                        .redirectionEndpoint(endpoint -> endpoint.baseUri("/auth/oauth2/callback/*"))
                        .successHandler(controller::googleSuccess)
                        .failureHandler((request, response, failure) -> controller.googleFailure(request, response, failure)))
                .build();
    }

    private static class DiscardGoogleTokens implements OAuth2AuthorizedClientRepository {
        @Override
        public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String id, Authentication principal,
                HttpServletRequest request) {
            return null;
        }

        @Override
        public void saveAuthorizedClient(OAuth2AuthorizedClient client, Authentication principal,
                HttpServletRequest request, HttpServletResponse response) {
        }

        @Override
        public void removeAuthorizedClient(String id, Authentication principal,
                HttpServletRequest request, HttpServletResponse response) {
        }
    }
}
