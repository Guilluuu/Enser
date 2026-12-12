package gal.usc.etse.es.shitRun.controller;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import com.fasterxml.jackson.annotation.JsonView;
import gal.usc.etse.es.shitRun.model.dto.ReviewDto;
import gal.usc.etse.es.shitRun.model.dto.User;
import gal.usc.etse.es.shitRun.model.dto.UserAchievementDto;
import gal.usc.etse.es.shitRun.service.AchievementService;
import gal.usc.etse.es.shitRun.service.ReviewService;
import gal.usc.etse.es.shitRun.service.UserService;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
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
    public ResponseEntity<List<User>> get(
            @Parameter(description = "Filter by exact, case-sensitive username")
            @RequestParam(required = false) @Nullable String username
    ) {
        return ResponseEntity.ok(users.list(username));
    }

    @Operation(summary = "List users by API version")
    @Parameter(name = "API-Version", in = io.swagger.v3.oas.annotations.enums.ParameterIn.HEADER, description = "0 returns a list. 1 (default) returns a page. Also selectable with ?version= or media type parameter v.")
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE, version = "1")
    @PreAuthorize("hasRole('USER')")
    @JsonView(User.Views.Public.class)
    public ResponseEntity<Page<User>> get(
            @Parameter(description = "Filter by exact, case-sensitive username")
            @RequestParam(required = false) @Nullable String username,
            @RequestParam(value = "page", required = false, defaultValue = "0") int page,
            @RequestParam(value = "size", required = false, defaultValue = "10") int pagesize,
            @RequestParam(value = "sort", required = false, defaultValue = "") List<String> sort
    ) {
        return ResponseEntity.ok(
                users.list(
                        PageRequests.of(page, pagesize, sort, Set.of("uuid", "username", "points", "level", "createdAt")),
                        username
                )
        );
    }

    @Operation(summary = "Read the current user", description = "Returns the authenticated user's profile, including their email and roles.")
    @GetMapping(path = "me", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    @JsonView(User.Views.Private.class)
    public ResponseEntity<User> getMe(Authentication authentication) {
        return ResponseEntity.ok(users.getByUsername(authentication.getName()));
    }

    @Operation(summary = "Read a user by UUID", description = "Returns the user's public profile.")
    @ApiResponse(responseCode = "200", description = "User found", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Unknown user", content = @Content)
    @GetMapping(path = "{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('USER')")
    @JsonView(User.Views.Public.class)
    public ResponseEntity<User> getUser(@PathVariable UUID id) {
        return ResponseEntity.of(users.findById(id));
    }

    @Operation(summary = "List achievements of a user")
    @GetMapping(path = "{id}/achievements", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<UserAchievementDto>> getUserAchievements(@PathVariable UUID id) {
        return ResponseEntity.ok(achievementService.getByUser(id));
    }

    @Operation(summary = "List reviews of a user")
    @GetMapping(path = "{id}/reviews", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<ReviewDto>> getUserReviews(@PathVariable UUID id) {
        return ResponseEntity.ok(reviewService.getByUser(id));
    }
}
