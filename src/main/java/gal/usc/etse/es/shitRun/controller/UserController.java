package gal.usc.etse.es.shitRun.controller;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;
import com.fasterxml.jackson.annotation.JsonView;
import gal.usc.etse.es.shitRun.model.dto.ReviewDto;
import gal.usc.etse.es.shitRun.model.dto.User;
import gal.usc.etse.es.shitRun.model.dto.UserAchievementDto;
import gal.usc.etse.es.shitRun.service.AchievementService;
import gal.usc.etse.es.shitRun.service.ReviewService;
import gal.usc.etse.es.shitRun.service.UserService;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;
import java.util.Set;

@NullMarked
@RestController
@RequestMapping("users")
@RequiredArgsConstructor
public class UserController {
    private final UserService users;
    private final AchievementService achievementService;
    private final ReviewService reviewService;

    @Operation(summary = "List users by API version")
    @Parameter(name = "API-Version", in = io.swagger.v3.oas.annotations.enums.ParameterIn.HEADER, description = "0 returns a list. 1 (default) returns a page. Also selectable with ?version= or media type parameter v.")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE, version = "0")
    @PreAuthorize("hasRole('USER')")
    @JsonView(User.Views.Public.class)
    public ResponseEntity<List<User>> get() {
        return ResponseEntity.ok(users.get());
    }

    @Operation(summary = "List users by API version")
    @Parameter(name = "API-Version", in = io.swagger.v3.oas.annotations.enums.ParameterIn.HEADER, description = "0 returns a list. 1 (default) returns a page. Also selectable with ?version= or media type parameter v.")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE, version = "1")
    @PreAuthorize("hasRole('USER')")
    @JsonView(User.Views.Public.class)
    public ResponseEntity<Page<User>> get(
            @RequestParam(value = "page", required = false, defaultValue = "0") int page,
            @RequestParam(value = "size", required = false, defaultValue = "10") int pagesize,
            @RequestParam(value = "sort", required = false, defaultValue = "") List<String> sort
    ) {
        return ResponseEntity.ok(
                users.get(
                        PageRequests.of(page, pagesize, sort, Set.of("uuid", "username", "points", "level", "createdAt"))
                )
        );
    }

    @Operation(summary = "Read the current user", description = "Returns the authenticated user's profile, including their email and roles.")
    @GetMapping(path = "me", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    @JsonView(User.Views.Private.class)
    public ResponseEntity<User> getMe(Authentication authentication) {
        return ResponseEntity.ok(users.get(authentication.getName()));
    }

    @Operation(summary = "Read a user by username", description = "Returns the user's public profile.")
    @GetMapping(path = "{username}", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('USER')")
    @JsonView(User.Views.Public.class)
    public ResponseEntity<User> getUser(@PathVariable String username) {
        return ResponseEntity.ok(users.get(username));
    }

    @Operation(summary = "List achievements of a user")
    @GetMapping(path = "{uuid}/achievements", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<UserAchievementDto>> getUserAchievements(@PathVariable UUID uuid) {
        return ResponseEntity.ok(achievementService.getByUser(uuid));
    }

    @Operation(summary = "List reviews of a user")
    @GetMapping(path = "{uuid}/reviews", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<ReviewDto>> getUserReviews(@PathVariable UUID uuid) {
        return ResponseEntity.ok(reviewService.getByUser(uuid));
    }
}
