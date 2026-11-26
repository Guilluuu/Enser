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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthenticationService {
    private final AuthenticationManager authenticationManager;
    private final KeyPair keyPair;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final StringRedisTemplate redis;

    @Value("${auth.jwt.ttl:PT15M}")
    private Duration tokenTTL;
    @Value("${auth.refresh.ttl:P7D}")
    private Duration refreshTTL;

    public record LoginResult(User user, String accessToken, String sessionVersion) {
        @Override public String toString() { return "LoginResult[user=" + user + "]"; }
    }

    public LoginResult login(User credentials) {
        String username = credentials.username();
        if (username == null || username.isBlank()) {
            username = userRepository.findByEmail(credentials.email() == null ? "" : credentials.email())
                    .map(gal.usc.etse.es.shitRun.model.entity.User::getUsername)
                    .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        }
        var auth = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(username, credentials.password()));
        var user = userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        return startSession(user);
    }

    public LoginResult startSession(gal.usc.etse.es.shitRun.model.entity.User user) {
        return issueToken(user, loginVersion(user.getUuid().toString()));
    }

    public LoginResult login(String refreshToken) {
        RefreshToken token = refreshTokenRepository.findById(refreshToken)
                .orElseThrow(InvalidRefreshTokenException::new);
        String version = token.getSessionVersion();
        if (version == null || !version.equals(currentVersion(token.getUser()))) {
            throw new InvalidRefreshTokenException();
        }
        // SET NX makes consumption single-use across processes; keys contain a digest, never the token.
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(
                "auth:used-refresh:" + digest(refreshToken), "1", refreshTTL))) {
            throw new InvalidRefreshTokenException();
        }
        refreshTokenRepository.deleteById(refreshToken);
        var user = userRepository.findById(UUID.fromString(token.getUser()))
                .orElseThrow(InvalidRefreshTokenException::new);
        return issueToken(user, version);
    }

    private LoginResult issueToken(gal.usc.etse.es.shitRun.model.entity.User entity, String version) {
        Instant now = Instant.now();
        String token = Jwts.builder().subject(entity.getUuid().toString()).id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now)).expiration(Date.from(now.plus(tokenTTL))).notBefore(Date.from(now))
                .claim("username", entity.getUsername())
                .claim("roles", entity.getAuthorities().stream().map(a -> a.getAuthority()).toList())
                .claim("sessionVersion", version).signWith(keyPair.getPrivate()).compact();
        return new LoginResult(User.from(entity), token, version);
    }

    public String regenerateRefreshToken(LoginResult login) {
        RefreshToken token = new RefreshToken(UUID.randomUUID().toString(), login.user().uuid().toString(),
                refreshTTL.toSeconds(), login.sessionVersion());
        refreshTokenRepository.deleteAllByUser(token.getUser());
        refreshTokenRepository.save(token);
        return token.getToken();
    }

    public Duration refreshTTL() { return refreshTTL; }

    public void invalidateTokens(String userUuid) {
        // A persistent generation also invalidates access tokens and refreshes racing with logout.
        redis.opsForValue().set("auth:version:" + userUuid, UUID.randomUUID().toString());
        refreshTokenRepository.deleteAllByUser(userUuid);
    }

    public User parseJWT(String token) {
        Claims claims = Jwts.parser().verifyWith(keyPair.getPublic()).build().parseSignedClaims(token).getPayload();
        String version = claims.get("sessionVersion", String.class);
        if (version == null || !version.equals(currentVersion(claims.getSubject()))) {
            throw new JwtException("Revoked token");
        }
        UUID uuid = UUID.fromString(claims.getSubject());
        return User.from(userRepository.findById(uuid)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown token subject")));
    }

    private String currentVersion(String user) {
        return redis.opsForValue().get("auth:version:" + user);
    }

    private String loginVersion(String user) {
        String version = currentVersion(user);
        if (version == null) {
            redis.opsForValue().setIfAbsent("auth:version:" + user, UUID.randomUUID().toString());
            version = currentVersion(user);
            if (version == null) throw new DataAccessResourceFailureException("Cannot establish authentication session");
        }
        return version;
    }

    private static String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public RoleHierarchy loadRoleHierarchy() {
        RoleHierarchyImpl.Builder builder = RoleHierarchyImpl.withRolePrefix("");
        roleRepository.findAll().forEach(role -> {
            if (!role.getIncludes().isEmpty()) {
                builder.role("ROLE_" + role.getRolename()).implies(
                        role.getIncludes().stream().map(i -> "ROLE_" + i.getRolename()).toArray(String[]::new));
            }
            if (!role.getPermissions().isEmpty()) {
                builder.role("ROLE_" + role.getRolename()).implies(
                        role.getPermissions().stream().map(p -> p.getResource() + ":" + p.getAction()).toArray(String[]::new));
            }
        });
        return builder.build();
    }
}
