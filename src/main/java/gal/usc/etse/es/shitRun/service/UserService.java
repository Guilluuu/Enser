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
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@NullMarked
@RequiredArgsConstructor
public class UserService implements UserDetailsService {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private GoogleAccounts googleAccounts;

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

    @Transactional(rollbackFor = DuplicateUserException.class)
    public User create(User user) throws DuplicateUserException {
        if (googleAccounts != null && user.email() != null) {
            googleAccounts.lockEmail(user.email());
            if (userRepository.existsByEmailIgnoreCaseAndGoogleSubjectIsNotNull(user.email())) {
                throw new DuplicateUserException(user.username());
            }
        }
        var dbUser = userRepository.findByUsername(user.username());
        if (dbUser.isPresent()) {
            throw new DuplicateUserException(user.username());
        }

        if (user.email() != null && userRepository.findByEmail(user.email()).isPresent()) {
            throw new DuplicateUserException(user.username());
        }

        Role userRole = roleRepository.findByRolename("USER");

        gal.usc.etse.es.shitRun.model.entity.User entity = new gal.usc.etse.es.shitRun.model.entity.User()
                .setUsername(user.username())
                .setPassword(passwordEncoder.encode(user.password()))
                .setEmail(user.email())
                .setCreatedAt(LocalDate.now())
                .setPoints(0)
                .setLevel(0)
                .addRole(userRole);

        return User.from(userRepository.save(entity));
    }
}
