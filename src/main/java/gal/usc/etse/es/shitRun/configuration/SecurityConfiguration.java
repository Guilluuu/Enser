package gal.usc.etse.es.shitRun.configuration;

import gal.usc.etse.es.shitRun.filter.JWTFilter;
import gal.usc.etse.es.shitRun.service.AuthenticationService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;

@Configuration
@EnableMethodSecurity()
@RequiredArgsConstructor
public class SecurityConfiguration {
    private final JWTFilter jwtFilter;
    private final AuthenticationService authenticationService;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors, Environment environment) {
        if (environment.getProperty("auth.local-http", Boolean.class, false)
                && !"127.0.0.1".equals(environment.getProperty("server.address"))) {
            throw new IllegalStateException("Local HTTP authentication requires server.address=127.0.0.1");
        }
        return http.authorizeHttpRequests(authorize ->
                        authorize.requestMatchers("/auth/**").permitAll()
                                .requestMatchers("/docs/**").permitAll()
                                .requestMatchers("/", "/index.html", "/assets/**", "/favicon.svg").permitAll()
                                .requestMatchers(org.springframework.http.HttpMethod.GET, "/images/**", "/reviews/*").permitAll()
                                .requestMatchers(org.springframework.http.HttpMethod.GET, "/toilets/**").permitAll()
                                .requestMatchers(org.springframework.http.HttpMethod.GET, "/achievements").permitAll()
                                .anyRequest().authenticated()

                )
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, ex) -> {
                            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                            errors.resolveException(request, response, null, new BadCredentialsException("Authentication required"));
                        })
                        .accessDeniedHandler((request, response, ex) -> errors.resolveException(request, response, null, ex)))
                .csrf(AbstractHttpConfigurer::disable)
                .addFilterAfter(jwtFilter, BasicAuthenticationFilter.class)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .build();
    }

    @Bean
    public FilterRegistrationBean<JWTFilter> jwtFilterRegistration() {
        FilterRegistrationBean<JWTFilter> registration = new FilterRegistrationBean<>(jwtFilter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    @DependsOnDatabaseInitialization
    public RoleHierarchy roleHierarchy() {
        return authenticationService.loadRoleHierarchy();
    }
}
