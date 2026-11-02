package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.exception.DuplicateUserException;
import gal.usc.etse.es.shitRun.model.dto.User;
import gal.usc.etse.es.shitRun.model.entity.Role;
import gal.usc.etse.es.shitRun.repository.RoleRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@NullMarked
@RequiredArgsConstructor
public class UserService implements UserDetailsService {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public gal.usc.etse.es.shitRun.model.entity.User loadUserByUsername(String username) throws UsernameNotFoundException {
        return userRepository.findByUsername(username).orElseThrow(() -> new UsernameNotFoundException(username));
    }

    public List<User> get() {
        return userRepository.findAll().stream().map(User::from).toList();
    }

    public Page<User> get(PageRequest page) {
        return userRepository.findAll(page).map(User::from);
    }

    public User get(String username) {
        return User.from(loadUserByUsername(username));
    }

    public User get(UUID uuid) {
        return User.from(userRepository.findById(uuid).orElseThrow(() -> new UsernameNotFoundException(uuid.toString())));
    }

    public gal.usc.etse.es.shitRun.model.entity.User getEntity(UUID uuid) {
        return userRepository.findById(uuid).orElseThrow(() -> new UsernameNotFoundException(uuid.toString()));
    }

    public User create(User user) throws DuplicateUserException {
        var dbUser = userRepository.findByUsername(user.username());
        if (dbUser.isPresent()) {
            throw new DuplicateUserException(dbUser.get());
        }

        if (user.email() != null && userRepository.findByEmail(user.email()).isPresent()) {
            throw new DuplicateUserException(gal.usc.etse.es.shitRun.model.entity.User.from(user));
        }

        Role userRole = roleRepository.findByRolename("USER");

        gal.usc.etse.es.shitRun.model.entity.User entity = gal.usc.etse.es.shitRun.model.entity.User.from(user, passwordEncoder)
                .setCreatedAt(LocalDate.now())
                .setPoints(0)
                .setLevel(0)
                .addRole(userRole);

        return User.from(userRepository.save(entity));
    }
}
