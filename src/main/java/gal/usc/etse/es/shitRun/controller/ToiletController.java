package gal.usc.etse.es.shitRun.controller;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import com.fasterxml.jackson.annotation.JsonView;
import gal.usc.etse.es.shitRun.model.dto.CreateToiletRequest;
import gal.usc.etse.es.shitRun.model.dto.NearestToiletDto;
import gal.usc.etse.es.shitRun.model.dto.ReviewDto;
import gal.usc.etse.es.shitRun.model.dto.ReviewCursorPage;
import jakarta.validation.constraints.Min;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import org.jspecify.annotations.Nullable;
import gal.usc.etse.es.shitRun.model.dto.ToiletDto;
import gal.usc.etse.es.shitRun.model.dto.ToiletImageDto;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.service.ReviewService;
import gal.usc.etse.es.shitRun.service.ToiletImageService;
import gal.usc.etse.es.shitRun.service.ToiletService;
import gal.usc.etse.es.shitRun.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.MvcUriComponentsBuilder;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.Set;

@NullMarked
@RestController
@RequestMapping("toilets")
@Tag(name = "toilets-controller", description = "Public toilets management, map search, and reviews")
@RequiredArgsConstructor
public class ToiletController {
    private final ToiletService toiletService;
    private final ReviewService reviewService;
    private final ToiletImageService imageService;
    private final UserService userService;

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid page, size or sort field",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(ToiletDto.Views.Summary.class)
    @PreAuthorize("permitAll()")
    @Operation(summary = "Get toilets list", description = "Get all toilets with optional filtering by city and tier")
    public ResponseEntity<Page<ToiletDto>> get(
            @RequestParam(value = "city", required = false) String city,
            @RequestParam(value = "tier", required = false) String tier,
            @RequestParam(value = "page", required = false, defaultValue = "0") int page,
            @RequestParam(value = "size", required = false, defaultValue = "10") int pagesize,
            @RequestParam(value = "sort", required = false, defaultValue = "") List<String> sort
    ) {
        return ResponseEntity.ok(
                toiletService.getAll(
                        city,
                        tier,
                        PageRequests.of(page, pagesize, sort, Set.of("id", "latitude", "longitude", "city", "tier", "averageStars", "creator", "hasGoldenCrown", "createdAt"))
                )
        );
    }

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Missing or invalid bounds",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(path = "map", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("permitAll()")
    @Operation(summary = "Find toilets in map bounding box", description = "Retrieve all toilets within geographic coordinates bounding box")
    public ResponseEntity<List<ToiletDto>> getInMap(
            @Parameter(description = "Minimum latitude", example = "42.8") @RequestParam BigDecimal minLat,
            @Parameter(description = "Maximum latitude", example = "42.9") @RequestParam BigDecimal maxLat,
            @Parameter(description = "Minimum longitude", example = "-8.6") @RequestParam BigDecimal minLng,
            @Parameter(description = "Maximum longitude", example = "-8.5") @RequestParam BigDecimal maxLng
    ) {
        return ResponseEntity.ok(toiletService.getInBoundingBox(minLat, maxLat, minLng, maxLng));
    }

    @ApiResponse(responseCode = "400", description = "Missing or invalid coordinates",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "200", description = "Nearest toilet with distance in metres", useReturnTypeSchema = true,
            headers = {@Header(name = "Cache-Control", description = "no-store", schema = @Schema(type = "string"))})
    @ApiResponse(responseCode = "204", description = "Empty catalogue", content = @Content,
            headers = {@Header(name = "Cache-Control", description = "no-store", schema = @Schema(type = "string"))})
    @GetMapping(path = "nearest", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("permitAll()")
    @Operation(summary = "Find the nearest public toilet", description = "Search the full catalogue by great-circle distance")
    public ResponseEntity<NearestToiletDto> getNearest(
            @RequestParam("latitude") @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
            @RequestParam("longitude") @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude
    ) {
        return toiletService.getNearest(latitude, longitude)
                .map(result -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result))
                .orElseGet(() -> ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build());
    }

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Unknown toilet",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(path = "{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @JsonView(ToiletDto.Views.Complete.class)
    @PreAuthorize("permitAll()")
    @Operation(summary = "Get toilet detail", description = "Get detailed information about a specific toilet")
    public ResponseEntity<ToiletDto> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(toiletService.getById(id));
    }

    @ApiResponse(responseCode = "400", description = "Invalid toilet coordinates or city",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "201", description = "Created", useReturnTypeSchema = true,
            headers = {@Header(name = "Location", description = "URI of the created resource", schema = @Schema(type = "string"))})
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('toilet:create')")
    @Operation(summary = "Create toilet", description = "Register a new public toilet")
    public ResponseEntity<ToiletDto> create(@RequestBody @Valid CreateToiletRequest request, Authentication authentication) {
        User user = userService.loadUserByUsername(authentication.getName());
        ToiletDto created = toiletService.create(request, user.getUuid());

        return ResponseEntity
                .created(MvcUriComponentsBuilder.fromMethodName(ToiletController.class, "getById", created.id()).build().toUri())
                .body(created);
    }

    @ApiResponse(responseCode = "200", description = "Highest rated toilet", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "No toilet for the requested city", content = @Content)
    @GetMapping(path = "month", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("permitAll()")
    @Operation(summary = "Get toilet of the month", description = "Retrieve the highest rated toilet (golden crown) for a given city")
    public ResponseEntity<ToiletDto> getToiletOfTheMonth(@RequestParam String city) {
        return toiletService.getToiletOfTheMonth(city)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @ApiResponse(responseCode = "204", description = "Monthly distinction recalculated", content = @Content)
    @PostMapping(path = "month/recalculate")
    @PreAuthorize("hasAuthority('toilet:update')")
    @Operation(summary = "Recalculate toilet of the month", description = "Admin action to recalculate golden crown distinction for a city")
    public ResponseEntity<Void> recalculateMonth(@RequestParam String city) {
        toiletService.recalculateGoldenCrown(city);
        return ResponseEntity.noContent().build();
    }

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid page or size",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(path = "{id}/reviews", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("permitAll()")
    @Operation(summary = "Get toilet reviews", description = "Retrieve paginated list of reviews for a toilet")
    public ResponseEntity<Page<ReviewDto>> getReviews(
            @PathVariable UUID id,
            @RequestParam(value = "page", required = false, defaultValue = "0") int page,
            @RequestParam(value = "size", required = false, defaultValue = "10") int pagesize
    ) {
        return ResponseEntity.ok(
                reviewService.getByToilet(id, PageRequests.of(page, pagesize, List.of("-createdAt"), Set.of("createdAt")))
        );
    }

    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid cursor or page size",
            content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping(path = "{id}/reviews/cursor", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("permitAll()")
    @Operation(summary = "Get toilet reviews by cursor", description = "Newest first (createdAt DESC, id DESC). Omit cursor for the first page; size must be 1–100 (default 10).")
    public ResponseEntity<ReviewCursorPage> getReviewsByCursor(
            @PathVariable UUID id,
            @RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size
    ) {
        return ResponseEntity.ok(reviewService.getByToiletCursor(id, cursor, size));
    }

    @GetMapping(path = "{id}/images", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("permitAll()")
    @Operation(summary = "Get toilet photo gallery", description = "Retrieve images uploaded for this toilet")
    public ResponseEntity<List<ToiletImageDto>> getImages(@PathVariable UUID id) {
        return ResponseEntity.ok(imageService.getByToilet(id));
    }
}
