package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.exception.InvalidRefreshTokenException;
import gal.usc.etse.es.shitRun.model.dto.User;
import gal.usc.etse.es.shitRun.model.entity.RefreshToken;
import gal.usc.etse.es.shitRun.repository.*;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import java.security.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthenticationSecurityTest {
    private static KeyPair keys;
    private final UserRepository users = mock(UserRepository.class);
    private final RefreshTokenRepository refresh = mock(RefreshTokenRepository.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final AuthenticationManager manager = mock(AuthenticationManager.class);
    private AuthenticationService service;
    private final UUID uuid = UUID.randomUUID();
    private final gal.usc.etse.es.shitRun.model.entity.User entity =
            new gal.usc.etse.es.shitRun.model.entity.User().setUuid(uuid).setUsername("alice").setRoles(Set.of());

    @BeforeAll static void keys() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keys = generator.generateKeyPair();
    }
    @BeforeEach void setup() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get("auth:version:" + uuid)).thenReturn("version-test-only");
        service = new AuthenticationService(manager, keys, users, mock(RoleRepository.class), refresh, redis);
        ReflectionTestUtils.setField(service, "tokenTTL", Duration.ofMinutes(15));
        ReflectionTestUtils.setField(service, "refreshTTL", Duration.ofDays(7));
        when(users.findById(uuid)).thenReturn(Optional.of(entity));
        when(users.findByUsername("alice")).thenReturn(Optional.of(entity));
        when(manager.authenticate(any())).thenReturn(UsernamePasswordAuthenticationToken.authenticated("alice", null, List.of()));
    }
    private AuthenticationService.LoginResult login() {
        return service.login(new User(null, "alice", "test-only", null, null, null, null, null));
    }
    @Test void refreshRepositoryActuallyDeletesMatchingRecordsInsteadOfOnlySelectingThem() {
        RefreshTokenRepository repository = mock(RefreshTokenRepository.class, CALLS_REAL_METHODS);
        var records = List.of(new RefreshToken("test-refresh", uuid.toString(), 60, "version-test-only"));
        when(repository.findByUser(uuid.toString())).thenReturn(records);
        assertEquals(records, repository.deleteAllByUser(uuid.toString()));
        verify(repository).deleteAll(records);
    }
    @Test void issuesVerifiableTokensWithoutReusingPasswordField() {
        var result = login();
        assertEquals(uuid, service.parseJWT(result.accessToken()).uuid());
        assertNull(result.user().password());
        assertFalse(result.toString().contains(result.accessToken()));
        var claims = Jwts.parser().verifyWith(keys.getPublic()).build().parseSignedClaims(result.accessToken()).getPayload();
        assertEquals(uuid.toString(), claims.getSubject());
        assertNotNull(claims.getId());
    }
    @Test void acceptsEmailLoginAndRejectsUnknownEmail() {
        when(users.findByEmail("alice@example.test")).thenReturn(Optional.of(entity));
        assertNotNull(service.login(new User(null, null, "test-only", "alice@example.test", null, null, null, null)));
        assertThrows(org.springframework.security.authentication.BadCredentialsException.class,
                () -> service.login(new User(null, null, "test-only", "missing@example.test", null, null, null, null)));
    }
    @Test void refreshIsSingleUseAndRetainsSessionVersion() {
        when(refresh.findById("refresh-test-only")).thenReturn(Optional.of(new RefreshToken("refresh-test-only", uuid.toString(), 60, "version-test-only")));
        when(values.setIfAbsent(anyString(), eq("1"), eq(Duration.ofDays(7)))).thenReturn(true, false);
        var result = service.login("refresh-test-only");
        assertEquals("version-test-only", result.sessionVersion());
        verify(refresh).deleteById("refresh-test-only");
        assertThrows(InvalidRefreshTokenException.class, () -> service.login("refresh-test-only"));
    }
    @Test void logoutRevokesAllIssuedAccessTokensAndOutstandingRefreshes() {
        var first = login();
        var second = login();
        doAnswer(call -> { when(values.get("auth:version:" + uuid)).thenReturn(call.getArgument(1)); return null; })
                .when(values).set(eq("auth:version:" + uuid), anyString());
        service.invalidateTokens(uuid.toString());
        verify(refresh).deleteAllByUser(uuid.toString());
        assertThrows(JwtException.class, () -> service.parseJWT(first.accessToken()));
        assertThrows(JwtException.class, () -> service.parseJWT(second.accessToken()));
        when(refresh.findById("old-refresh")).thenReturn(Optional.of(new RefreshToken("old-refresh", uuid.toString(), 60, "version-test-only")));
        assertThrows(InvalidRefreshTokenException.class, () -> service.login("old-refresh"));
        assertNotNull(service.parseJWT(login().accessToken()));
    }
    @Test void losingRedisStateNeverResurrectsAnIssuedToken() {
        var result = login();
        when(values.get("auth:version:" + uuid)).thenReturn(null);
        assertThrows(JwtException.class, () -> service.parseJWT(result.accessToken()));
        doAnswer(call -> {
            when(values.get("auth:version:" + uuid)).thenReturn(call.getArgument(1));
            return true;
        }).when(values).setIfAbsent(eq("auth:version:" + uuid), anyString());
        var newLogin = login();
        assertNotEquals(result.sessionVersion(), newLogin.sessionVersion());
        assertThrows(JwtException.class, () -> service.parseJWT(result.accessToken()));
        assertEquals(uuid, service.parseJWT(newLogin.accessToken()).uuid());
    }
    @Test void rejectsExpiredForgedAndMalformedTokens() throws Exception {
        String expired = Jwts.builder().subject(uuid.toString()).expiration(Date.from(Instant.now().minusSeconds(1)))
                .signWith(keys.getPrivate()).compact();
        assertThrows(JwtException.class, () -> service.parseJWT(expired));
        var other = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        String forged = Jwts.builder().subject(uuid.toString()).signWith(other.getPrivate()).compact();
        assertThrows(JwtException.class, () -> service.parseJWT(forged));
        assertThrows(JwtException.class, () -> service.parseJWT("invalid"));
    }
}
