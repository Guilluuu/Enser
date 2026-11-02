package gal.usc.etse.es.shitRun.model.entity;

import jakarta.persistence.*;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;

@Entity
@Table(name = "users")
@Getter
@Setter
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@SuppressWarnings("unused")
public class User implements UserDetails {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID uuid;

    @Column(unique = true, nullable = false, length = 50)
    private String username;

    @Column(nullable = false)
    private String password;

    @Column(unique = true, nullable = false)
    private String email;

    @Column(nullable = false)
    private int points = 0;

    @Column(nullable = false)
    private int level = 0;

    @Column(name = "created_at", nullable = false)
    private LocalDate createdAt;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "user_roles",
            joinColumns = @JoinColumn(name = "uuid"),
            inverseJoinColumns = @JoinColumn(name = "role"))
    private Set<Role> roles;

    public static User from(gal.usc.etse.es.shitRun.model.dto.User user, PasswordEncoder passwordEncoder) {
        return new User(
                user.uuid(),
                user.username(),
                user.password() != null ? passwordEncoder.encode(user.password()) : null,
                user.email(),
                user.points() != null ? user.points() : 0,
                user.level() != null ? user.level() : 0,
                user.createdAt() != null ? user.createdAt() : LocalDate.now(),
                null
        );
    }

    public static User from(gal.usc.etse.es.shitRun.model.dto.User user) {
        return new User(
                user.uuid(),
                user.username(),
                user.password(),
                user.email(),
                user.points() != null ? user.points() : 0,
                user.level() != null ? user.level() : 0,
                user.createdAt() != null ? user.createdAt() : LocalDate.now(),
                user.roles() != null ? user.roles().stream().map(role -> new Role(role, null, null)).collect(Collectors.toSet()) : new HashSet<>()
        );
    }

    @Override
    @NonNull
    public Collection<? extends GrantedAuthority> getAuthorities() {
        if (roles == null) return Set.of();
        return roles.stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role.getRolename())).toList();
    }

    public User addRole(Role role) {
        if (this.roles == null) {
            this.roles = new HashSet<>();
        }
        this.roles.add(role);
        return this;
    }
}