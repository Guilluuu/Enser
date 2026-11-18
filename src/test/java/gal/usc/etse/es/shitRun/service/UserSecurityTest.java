package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.model.dto.User;
import gal.usc.etse.es.shitRun.model.entity.Role;
import gal.usc.etse.es.shitRun.repository.RoleRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserSecurityTest {
    @Test
    void passwordsAreAcceptedButNeverSerializedOrIncludedInLogs() {
        ObjectMapper mapper = new ObjectMapper();
        User input = mapper.readValue("{\"username\":\"alice\",\"password\":\"test-only\"}", User.class);
        assertEquals("test-only", input.password());
        assertFalse(mapper.valueToTree(input).has("password"));
        assertFalse(input.toString().contains("test-only"));
        var entity = new gal.usc.etse.es.shitRun.model.entity.User().setPassword("hash-test-only");
        assertNull(User.from(entity).password());
        assertFalse(mapper.writeValueAsString(User.from(entity)).contains("hash-test-only"));
    }

    @Test
    void registrationIgnoresClientIdentityRolesAndGamification() throws Exception {
        UserRepository users = mock(UserRepository.class);
        RoleRepository roles = mock(RoleRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        when(encoder.encode("test-only")).thenReturn("encoded-test-only");
        when(roles.findByRolename("USER")).thenReturn(new Role("USER", Set.of(), Set.of()));
        when(users.save(any())).thenAnswer(call -> {
            gal.usc.etse.es.shitRun.model.entity.User saved = call.getArgument(0);
            assertNull(saved.getUuid());
            assertEquals(0, saved.getPoints());
            assertEquals(0, saved.getLevel());
            assertEquals(LocalDate.now(), saved.getCreatedAt());
            assertEquals(Set.of("USER"), saved.getRoles().stream().map(Role::getRolename).collect(java.util.stream.Collectors.toSet()));
            assertEquals("encoded-test-only", saved.getPassword());
            return saved.setUuid(UUID.randomUUID());
        });
        User input = new User(UUID.randomUUID(), "alice", "test-only", "alice@example.test", 999, 99,
                LocalDate.of(2000, 1, 1), Set.of("ADMIN"));
        User result = new UserService(users, roles, encoder).create(input);
        assertNotEquals(input.uuid(), result.uuid());
        assertNull(result.password());
        verify(users).save(any());
    }

    @Test
    void registrationAndLoginValidateCredentialsInSeparateGroups() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            User invalid = new User(null, "", "", "not-an-email", null, null, null, null);
            assertEquals(3, validator.validate(invalid, User.Registration.class).size());
            User emailLogin = new User(null, null, "test-only", "alice@example.test", null, null, null, null);
            assertTrue(validator.validate(emailLogin, User.Login.class).isEmpty());
        }
    }
}
