package gal.usc.etse.es.shitRun.controller;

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
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@NullMarked
@RestController
@RequestMapping("users")
@RequiredArgsConstructor
public class UserController {
    private final UserService users;
    private final AchievementService achievementService;
    private final ReviewService reviewService;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE, version = "0")
    @PreAuthorize("hasRole('USER')")
    @JsonView(User.Views.Public.class)
    public ResponseEntity<List<User>> get() {
        return ResponseEntity.ok(users.get());
    }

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
                        PageRequest.of(
                                page,
                                pagesize,
                                Sort.by(sort.stream().map(key -> key.startsWith("-") ? Sort.Order.desc(key.substring(1)) : Sort.Order.asc(key)).toList())
                        )
                )
        );
    }

    @GetMapping(path = "me", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    @JsonView(User.Views.Public.class)
    public ResponseEntity<User> getMe(Authentication authentication) {
        return ResponseEntity.ok(users.get(authentication.getName()));
    }

    @GetMapping(path = "{username}", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('USER')")
    @JsonView(User.Views.Public.class)
    public ResponseEntity<User> getUser(@PathVariable String username) {
        return ResponseEntity.ok(users.get(username));
    }

    @GetMapping(path = "{uuid}/achievements", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<UserAchievementDto>> getUserAchievements(@PathVariable UUID uuid) {
        return ResponseEntity.ok(achievementService.getByUser(uuid));
    }

    @GetMapping(path = "{uuid}/reviews", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<List<ReviewDto>> getUserReviews(@PathVariable UUID uuid) {
        return ResponseEntity.ok(reviewService.getByUser(uuid));
    }
}
