package gal.usc.etse.es.shitRun.controller;

import gal.usc.etse.es.shitRun.exception.DuplicateReviewException;
import gal.usc.etse.es.shitRun.exception.DuplicateUserException;
import gal.usc.etse.es.shitRun.exception.InvalidRefreshTokenException;
import gal.usc.etse.es.shitRun.exception.InvalidReviewPatchException;
import gal.usc.etse.es.shitRun.exception.RateLimitExceededException;
import gal.usc.etse.es.shitRun.exception.ReviewNotFoundException;
import gal.usc.etse.es.shitRun.exception.ToiletNotFoundException;
import io.jsonwebtoken.JwtException;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.MvcUriComponentsBuilder;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class ErrorController extends ResponseEntityExceptionHandler {
    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handle(DataIntegrityViolationException ex) {
        return problem(ex, HttpStatus.CONFLICT, "Data conflict", "The operation conflicts with existing data.", "data-conflict");
    }

    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ErrorResponse handle(DataAccessException ex) {
        return problem(ex, HttpStatus.SERVICE_UNAVAILABLE, "Service unavailable", "Data storage is temporarily unavailable.", "storage-unavailable");
    }

    private ErrorResponse problem(Exception ex, HttpStatus status, String title, String detail, String type) {
        ProblemDetail error = ProblemDetail.forStatusAndDetail(status, detail);
        error.setTitle(title);
        error.setType(MvcUriComponentsBuilder.fromController(ErrorController.class).pathSegment("error", type).build().toUri());
        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ProblemDetail> handle(RateLimitExceededException ex) {
        var error = problem(ex, HttpStatus.TOO_MANY_REQUESTS, "Too many requests", ex.getMessage(), "rate-limit-exceeded");
        return ResponseEntity.status(error.getStatusCode())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(ex.getRetryAfterSeconds()))
                .body(error.getBody());
    }

    @ExceptionHandler(InvalidReviewPatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ApiResponse(responseCode = "400", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ErrorResponse handle(InvalidReviewPatchException ex) {
        return problem(ex, HttpStatus.BAD_REQUEST, "Invalid review patch", ex.getMessage(), "invalid-review-patch");
    }

    @ExceptionHandler(ToiletNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ApiResponse(
            responseCode = "404",
            content = @Content(
                    schema = @Schema(implementation = ProblemDetail.class)
            )
    )
    public ErrorResponse handle(ToiletNotFoundException ex) {
        return problem(ex, HttpStatus.NOT_FOUND, "Toilet not found", "The toilet with ID=" + ex.getId() + " cannot be found.", "toilet-not-found");
    }

    @ExceptionHandler(ReviewNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ApiResponse(
            responseCode = "404",
            content = @Content(
                    schema = @Schema(implementation = ProblemDetail.class)
            )
    )
    public ErrorResponse handle(ReviewNotFoundException ex) {
        return problem(ex, HttpStatus.NOT_FOUND, "Review not found", "The review with ID=" + ex.getId() + " cannot be found.", "review-not-found");
    }

    @ExceptionHandler(DuplicateReviewException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    @ApiResponse(
            responseCode = "409",
            content = @Content(
                    schema = @Schema(implementation = ProblemDetail.class)
            )
    )
    public ErrorResponse handle(DuplicateReviewException ex) {
        return problem(ex, HttpStatus.CONFLICT, "Review already exists", "Ya has publicado una reseña para este baño. Puedes editar la reseña existente.", "duplicate-review");
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorResponse handle(AccessDeniedException ex) {
        return problem(ex, HttpStatus.FORBIDDEN, "Access denied", "No tienes permiso para realizar esta operación.", "access-denied");
    }

    @ExceptionHandler(BadCredentialsException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    @ApiResponse(
            responseCode = "401",
            content = @Content(
                    schema = @Schema(implementation = ProblemDetail.class)
            )
    )
    public ErrorResponse handle(BadCredentialsException ex) {
        return problem(ex, HttpStatus.UNAUTHORIZED, ex.getMessage(), "Provided credentials do not match any registered user", "bad-credentials");
    }

    @ExceptionHandler(JwtException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    @ApiResponse(
            responseCode = "401",
            content = @Content(
                    schema = @Schema(implementation = ProblemDetail.class)
            )
    )
    public ErrorResponse handle(JwtException ex) {
        return problem(ex, HttpStatus.UNAUTHORIZED, "The token has expired", "The access token is invalid or has expired.", "expired-token");
    }

    @ExceptionHandler(DuplicateUserException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    @ApiResponse(
            responseCode = "409",
            content = @Content(
                    schema = @Schema(implementation = ProblemDetail.class)
            )
    )
    public ErrorResponse handle(DuplicateUserException ex) {
        return problem(ex, HttpStatus.CONFLICT, "User already exists!", "Username " + ex.getUsername() + " already exists in the database.", "duplicated-user");
    }

    @ExceptionHandler(InvalidRefreshTokenException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    @ApiResponse(
            responseCode = "401",
            content = @Content(
                    schema = @Schema(implementation = ProblemDetail.class)
            )
    )
    public ErrorResponse handle(InvalidRefreshTokenException ex) {
        return problem(ex, HttpStatus.UNAUTHORIZED, "Invalid refresh token!", "The refresh token is invalid or has expired.", "refresh-token-user");
    }
}
