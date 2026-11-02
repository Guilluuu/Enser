package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.exception.InvalidRefreshTokenException;
import gal.usc.etse.es.shitRun.model.dto.User;
import gal.usc.etse.es.shitRun.model.entity.RefreshToken;
import gal.usc.etse.es.shitRun.repository.RefreshTokenRepository;
import gal.usc.etse.es.shitRun.repository.RoleRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class AuthenticationService {
    private final AuthenticationManager authenticationManager;
    private final KeyPair keyPair;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    @Value("${auth.jwt.ttl:PT15M}")
    private Duration tokenTTL;

    @Value("${auth.refresh.ttl:PT72H}")
    private Duration refreshTTL;

    @Retryable(
            maxRetries = 3,
            delay = 300,
            jitter = 50,
            timeUnit = TimeUnit.MILLISECONDS,
            multiplier = 2
    )
    @ConcurrencyLimit(10)
    public User login(User user) throws AuthenticationException {
        Authentication auth = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(user.username(), user.password())
        );

        gal.usc.etse.es.shitRun.model.entity.User userEntity = userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new UsernameNotFoundException(auth.getName()));

        List<String> roles = auth.getAuthorities()
                .stream()
                .filter(authority -> authority instanceof SimpleGrantedAuthority)
                .map(GrantedAuthority::getAuthority)
                .toList();

        String token = Jwts.builder()
                .subject(userEntity.getUuid().toString())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(tokenTTL)))
                .notBefore(Date.from(Instant.now()))
                .claim("username", userEntity.getUsername())
                .claim("roles", roles)
                .signWith(keyPair.getPrivate())
                .compact();

        return new User(
                userEntity.getUuid(),
                userEntity.getUsername(),
                token,
                userEntity.getEmail(),
                userEntity.getPoints(),
                userEntity.getLevel(),
                userEntity.getCreatedAt(),
                new HashSet<>(roles)
        );
    }

    public User login(String refreshToken) throws InvalidRefreshTokenException {
        Optional<RefreshToken> token = refreshTokenRepository.findByToken(refreshToken);

        if (token.isPresent()) {
            UUID userUuid = UUID.fromString(token.get().getUser());
            var user = userRepository.findById(userUuid)
                    .orElseThrow(() -> new UsernameNotFoundException(token.get().getUser()));

            return loginWithEntity(user);
        }

        throw new InvalidRefreshTokenException(refreshToken);
    }

    public User loginWithEntity(gal.usc.etse.es.shitRun.model.entity.User userEntity) {
        List<String> roles = userEntity.getRoles().stream()
                .map(role -> "ROLE_" + role.getRolename())
                .toList();

        String token = Jwts.builder()
                .subject(userEntity.getUuid().toString())
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(tokenTTL)))
                .notBefore(Date.from(Instant.now()))
                .claim("username", userEntity.getUsername())
                .claim("roles", roles)
                .signWith(keyPair.getPrivate())
                .compact();

        return new User(
                userEntity.getUuid(),
                userEntity.getUsername(),
                token,
                userEntity.getEmail(),
                userEntity.getPoints(),
                userEntity.getLevel(),
                userEntity.getCreatedAt(),
                new HashSet<>(roles)
        );
    }

    public String regenerateRefreshToken(User user) {
        UUID uuid = UUID.randomUUID();
        RefreshToken refreshToken = new RefreshToken(uuid.toString(), user.uuid().toString(), refreshTTL.toSeconds());
        refreshTokenRepository.deleteAllByUser(user.uuid().toString());
        refreshTokenRepository.save(refreshToken);

        return refreshToken.getToken();
    }

    public void invalidateTokens(String userUuid) {
        refreshTokenRepository.deleteAllByUser(userUuid);
    }

    public User parseJWT(String token) throws JwtException {
        Claims claims = Jwts.parser()
                .verifyWith(keyPair.getPublic())
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String sub = claims.getSubject();
        UUID userUuid = UUID.fromString(sub);
        var user = userRepository.findById(userUuid);

        if (user.isPresent()) {
            return User.from(user.get());
        } else {
            throw new UsernameNotFoundException("User not found: " + sub);
        }
    }

    public RoleHierarchy loadRoleHierarchy() {
        RoleHierarchyImpl.Builder builder = RoleHierarchyImpl.withRolePrefix("");

        roleRepository.findAll().forEach(role -> {
            if (!role.getIncludes().isEmpty()) {
                builder.role("ROLE_" + role.getRolename()).implies(
                        role.getIncludes().stream().map(i -> "ROLE_" + i.getRolename()).toArray(String[]::new)
                );
            }
            if (!role.getPermissions().isEmpty()) {
                builder.role("ROLE_" + role.getRolename()).implies(
                        role.getPermissions().stream().map(p -> p.getResource() + ":" + p.getAction()).toArray(String[]::new)
                );
            }
        });

        return builder.build();
    }
}
