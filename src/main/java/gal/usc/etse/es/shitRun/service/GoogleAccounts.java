package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.repository.RoleRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class GoogleAccounts {
    private final UserRepository users;
    private final RoleRepository roles;
    private final JdbcTemplate jdbc;

    public void lockEmail(String email) {
        jdbc.query("select pg_advisory_xact_lock(hashtextextended(upper(?), 0))",
                result -> { return null; }, email);
    }

    @Transactional
    public User create(String subject, String email, String username) {
        lockEmail(email);
        if (users.findByGoogleSubject(subject).isPresent() || users.existsByEmailIgnoreCase(email)) {
            throw new Conflict("email_in_use");
        }
        if (users.findByUsername(username).isPresent()) {
            throw new Conflict("username_taken");
        }
        return users.saveAndFlush(new User().setGoogleSubject(subject).setEmail(email)
                .setUsername(username).setPassword("{google-only}").setCreatedAt(LocalDate.now())
                .addRole(roles.findByRolename("USER")));
    }

    public static class Conflict extends RuntimeException {
        public Conflict(String code) {
            super(code);
        }
    }
}
