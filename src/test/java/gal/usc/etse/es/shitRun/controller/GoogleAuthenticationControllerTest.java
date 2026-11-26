package gal.usc.etse.es.shitRun.controller;

import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import gal.usc.etse.es.shitRun.service.AuthenticationService;
import gal.usc.etse.es.shitRun.service.GoogleAccounts;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.csrf.DefaultCsrfToken;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GoogleAuthenticationControllerTest {
    private final UserRepository users = mock(UserRepository.class);
    private final GoogleAccounts accounts = mock(GoogleAccounts.class);
    private final AuthenticationService auth = mock(AuthenticationService.class);
    private final GoogleAuthenticationController controller =
            new GoogleAuthenticationController(users, accounts, auth, new AuthenticationController(auth, null));
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @Test
    void newIdentityRequiresAnAliasAndCompletingSignupConsumesThePendingIdentity() {
        controller.googleSuccess(request, response, identity(true));
        assertEquals("/?googleAuth=signup", response.getHeader("Location"));
        assertNull(response.getHeader("Set-Cookie"));
        var csrf = new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "csrf");
        assertEquals(200, controller.signupState(request, csrf).getStatusCode().value());

        when(accounts.create("google-sub", "hello@example.test", "taken"))
                .thenThrow(new GoogleAccounts.Conflict("username_taken"));
        assertEquals(409, controller.signup(request, response, new GoogleAuthenticationController.Signup("taken"))
                .getStatusCode().value());

        var entity = new User().setUsername("chosen");
        when(accounts.create("google-sub", "hello@example.test", "chosen")).thenReturn(entity);
        stubSession(entity);
        assertEquals(204, controller.signup(request, response, new GoogleAuthenticationController.Signup("chosen"))
                .getStatusCode().value());
        assertTrue(response.getHeader("Set-Cookie").contains("SameSite=Strict"));
        assertEquals(410, controller.signupState(request, csrf).getStatusCode().value());
    }

    @Test
    void existingIdentityUsesItsSubjectAndExistingLocalEmailDoesNotLink() {
        var entity = new User().setUsername("original");
        when(users.findByGoogleSubject("google-sub")).thenReturn(Optional.of(entity));
        stubSession(entity);
        controller.googleSuccess(request, response, identity(false));
        assertEquals("/?googleAuth=success", response.getHeader("Location"));
        verifyNoInteractions(accounts);

        when(users.findByGoogleSubject("google-sub")).thenReturn(Optional.empty());
        when(users.existsByEmailIgnoreCase("hello@example.test")).thenReturn(true);
        var collision = new MockHttpServletResponse();
        controller.googleSuccess(request, collision, identity(true));
        assertEquals("/?googleAuth=email_in_use", collision.getHeader("Location"));
        assertNull(collision.getHeader("Set-Cookie"));
    }

    @Test
    void unverifiedEmailAndProviderCancellationDoNotStartSignup() {
        controller.googleSuccess(request, response, identity(false));
        assertEquals("/?googleAuth=error", response.getHeader("Location"));
        controller.googleFailure(request, response, new OAuth2AuthenticationException("access_denied"));
        assertEquals("/?googleAuth=cancelled", response.getHeader("Location"));
        assertNull(request.getSession(false));
        verifyNoInteractions(accounts, auth);
    }

    private Authentication identity(boolean emailVerified) {
        var principal = mock(Authentication.class);
        var user = mock(OidcUser.class);
        var idToken = mock(OidcIdToken.class);
        when(principal.getPrincipal()).thenReturn(user);
        when(user.getSubject()).thenReturn("google-sub");
        when(user.getIdToken()).thenReturn(idToken);
        when(idToken.getEmail()).thenReturn("hello@example.test");
        when(idToken.getEmailVerified()).thenReturn(emailVerified);
        return principal;
    }

    private void stubSession(User entity) {
        var login = new AuthenticationService.LoginResult(null, "access", "session");
        when(auth.startSession(entity)).thenReturn(login);
        when(auth.regenerateRefreshToken(login)).thenReturn("refresh");
        when(auth.refreshTTL()).thenReturn(Duration.ofDays(7));
    }
}
