package gal.usc.etse.es.shitRun.model.dto;

import com.fasterxml.jackson.annotation.JsonView;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import gal.usc.etse.es.shitRun.model.entity.Role;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public record User(
        @JsonView(Views.Public.class)
        UUID uuid,
        @JsonView(Views.Public.class)
        @NotBlank(groups = Registration.class) @Size(max = 50, groups = Registration.class)
        String username,
        @JsonView(Views.Private.class)
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotBlank(groups = {Registration.class, Login.class})
        String password,
        @JsonView(Views.Private.class)
        @NotBlank(groups = Registration.class) @Email(groups = Registration.class)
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
                null,
                user.getEmail(),
                user.getPoints(),
                user.getLevel(),
                user.getCreatedAt(),
                user.getRoles() != null ? user.getRoles().stream().map(Role::getRolename).collect(Collectors.toSet()) : Set.of()
        );
    }

    public interface Registration {}
    public interface Login {}

    @Override
    public String toString() {
        return "User[uuid=" + uuid + ", username=" + username + "]";
    }

    public interface Views {
        interface Public {
        }

        interface Private extends Public {
        }
    }
}
