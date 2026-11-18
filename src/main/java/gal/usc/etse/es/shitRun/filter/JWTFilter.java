package gal.usc.etse.es.shitRun.filter;

import gal.usc.etse.es.shitRun.service.AuthenticationService;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import java.io.IOException;

@Component
public class JWTFilter extends OncePerRequestFilter {
    private final AuthenticationService authentication;
    private final HandlerExceptionResolver errors;

    public JWTFilter(AuthenticationService authentication,
                     @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
        this.authentication = authentication;
        this.errors = errors;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return switch (request.getRequestURI().substring(request.getContextPath().length())) {
            case "/auth/login", "/auth/register", "/auth/refresh" -> true;
            default -> false;
        };
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null) {
            try {
                if (!header.startsWith("Bearer ")) throw new BadCredentialsException("Invalid bearer token");
                var user = authentication.parseJWT(header.substring(7));
                var principal = UsernamePasswordAuthenticationToken.authenticated(user.username(), null,
                        user.roles().stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList());
                SecurityContextHolder.getContext().setAuthentication(principal);
            } catch (JwtException | AuthenticationException | IllegalArgumentException ex) {
                SecurityContextHolder.clearContext();
                response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                errors.resolveException(request, response, null, new BadCredentialsException("Invalid or expired access token"));
                return;
            } catch (DataAccessException ex) {
                SecurityContextHolder.clearContext();
                errors.resolveException(request, response, null, ex);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
