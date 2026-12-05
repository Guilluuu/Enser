package gal.usc.etse.es.shitRun.controller;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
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
import org.springframework.http.ProblemDetail;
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

    @ApiResponse(responseCode = "404", description = "Unknown toilet",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "User already reviewed this toilet",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "400", description = "Invalid review",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "201", description = "Created", useReturnTypeSchema = true,
            headers = {@Header(name = "Location", description = "URI of the created resource", schema = @Schema(type = "string"))})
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

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Unknown review",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "400", description = "Invalid review",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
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

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Unknown review",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "400", description = "Invalid JSON Patch or resulting review",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
            content = @Content(mediaType = "application/json-patch+json", array = @ArraySchema(schema = @Schema(type = "object")), examples = @io.swagger.v3.oas.annotations.media.ExampleObject(value = "[{\"op\":\"replace\",\"path\":\"/stars\",\"value\":4}]")))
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

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Unknown review",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(path = "reviews/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("permitAll()")
    @Operation(summary = "Get review detail", description = "Retrieve a review by its ID")
    public ResponseEntity<ReviewDto> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(reviewService.getById(id));
    }
}
