package gal.usc.etse.es.shitRun.model.dto;

import com.fasterxml.jackson.annotation.JsonView;
import gal.usc.etse.es.shitRun.model.entity.Role;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public record User(
        @JsonView(Views.Public.class)
        UUID uuid,
        @JsonView(Views.Public.class)
        String username,
        @JsonView(Views.Private.class)
        String password,
        @JsonView(Views.Public.class)
        String email,
        @JsonView(Views.Public.class)
        Integer points,
        @JsonView(Views.Public.class)
        Integer level,
        @JsonView(Views.Public.class)
        LocalDate createdAt,
        @JsonView(Views.Private.class)
        Set<String> roles
) {
    public static User from(gal.usc.etse.es.shitRun.model.entity.User user) {
        return new User(
                user.getUuid(),
                user.getUsername(),
                user.getPassword(),
                user.getEmail(),
                user.getPoints(),
                user.getLevel(),
                user.getCreatedAt(),
                user.getRoles() != null ? user.getRoles().stream().map(Role::getRolename).collect(Collectors.toSet()) : Set.of()
        );
    }

    public interface Views {
        interface Public {
        }

        interface Private extends Public {
        }
    }
}
