package gal.usc.etse.es.shitRun.controller;

import gal.usc.etse.es.shitRun.model.dto.ReviewDto;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.ratelimit.RateLimited;
import gal.usc.etse.es.shitRun.service.ReviewService;
import gal.usc.etse.es.shitRun.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.MvcUriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.util.UUID;

@NullMarked
@RestController
@Tag(name = "reviews-controller", description = "Opinions, ratings and toilet feedback")
@RequiredArgsConstructor
public class ReviewController {
    private final ReviewService reviewService;
    private final UserService userService;

    @PostMapping(path = "toilets/{toiletId}/reviews", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('review:create')")
    @RateLimited(perMinute = 10, perDay = 100)
    @Operation(summary = "Submit a review", description = "Rate and review a toilet, updating its average stars, tier, and gaining user XP")
    public ResponseEntity<ReviewDto> create(
            @PathVariable UUID toiletId,
            @RequestBody @Valid ReviewDto reviewDto,
            Authentication authentication
    ) {
        User user = userService.loadUserByUsername(authentication.getName());
        ReviewDto created = reviewService.create(toiletId, reviewDto, user.getUuid());

        return ResponseEntity
                .created(MvcUriComponentsBuilder.fromMethodName(ReviewController.class, "getById", created.id()).build().toUri())
                .body(created);
    }

    @PutMapping(path = "reviews/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('review:update')")
    @Operation(summary = "Update your review", description = "Edit your own review and recalculate toilet statistics without awarding XP")
    public ResponseEntity<ReviewDto> update(
            @PathVariable UUID id,
            @RequestBody @Valid ReviewDto reviewDto,
            Authentication authentication
    ) {
        User user = userService.loadUserByUsername(authentication.getName());
        return ResponseEntity.ok(reviewService.update(id, reviewDto, user.getUuid()));
    }

    @PatchMapping(path = {"reviews/{id}", "api/reviews/{id}"}, consumes = "application/json-patch+json", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('review:update')")
    @Operation(summary = "Partially update your review", description = "Apply JSON-Patch to editable fields; only the author can edit. Scores and flags are required; opinionText may be removed.")
    public ResponseEntity<ReviewDto> patch(
            @PathVariable UUID id,
            @RequestBody JsonNode operations,
            Authentication authentication
    ) {
        User user = userService.loadUserByUsername(authentication.getName());
        return ResponseEntity.ok(reviewService.patch(id, operations, user.getUuid()));
    }

    @GetMapping(path = "reviews/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("permitAll()")
    @Operation(summary = "Get review detail", description = "Retrieve a review by its ID")
    public ResponseEntity<ReviewDto> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(reviewService.getById(id));
    }
}
