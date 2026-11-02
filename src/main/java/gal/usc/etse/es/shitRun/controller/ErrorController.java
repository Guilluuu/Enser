package gal.usc.etse.es.shitRun.controller;

import gal.usc.etse.es.shitRun.exception.DuplicateReviewException;
import gal.usc.etse.es.shitRun.exception.DuplicateUserException;
import gal.usc.etse.es.shitRun.exception.InvalidRefreshTokenException;
import gal.usc.etse.es.shitRun.exception.ReviewNotFoundException;
import gal.usc.etse.es.shitRun.exception.ToiletNotFoundException;
import io.jsonwebtoken.JwtException;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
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
    @ExceptionHandler(ToiletNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ApiResponse(
            responseCode = "404",
            content = @Content(
                    schema = @Schema(implementation = ProblemDetail.class)
            )
    )
    public ErrorResponse handle(ToiletNotFoundException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        error.setDetail("The toilet with ID=" + ex.getId() + " cannot be found.");
        error.setType(MvcUriComponentsBuilder.fromController(ErrorController.class).pathSegment("error", "toilet-not-found").build().toUri());
        error.setTitle("Toilet not found");

        return ErrorResponse.builder(ex, error).build();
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
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        error.setDetail("The review with ID=" + ex.getId() + " cannot be found.");
        error.setType(MvcUriComponentsBuilder.fromController(ErrorController.class).pathSegment("error", "review-not-found").build().toUri());
        error.setTitle("Review not found");

        return ErrorResponse.builder(ex, error).build();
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
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        error.setDetail("Ya has publicado una reseña para este baño. Puedes editar la reseña existente.");
        error.setType(MvcUriComponentsBuilder.fromController(ErrorController.class).pathSegment("error", "duplicate-review").build().toUri());
        error.setTitle("Review already exists");

        return ErrorResponse.builder(ex, error).build();
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ErrorResponse handle(AccessDeniedException ex) {
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        error.setTitle("Access denied");
        error.setDetail("No tienes permiso para realizar esta operación.");
        error.setType(MvcUriComponentsBuilder.fromController(ErrorController.class).pathSegment("error", "access-denied").build().toUri());
        return ErrorResponse.builder(ex, error).build();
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
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.UNAUTHORIZED);
        error.setDetail("Provided credentials do not match any registered user");
        error.setType(MvcUriComponentsBuilder.fromController(ErrorController.class).pathSegment("error", "bad-credentials").build().toUri());
        error.setTitle(ex.getMessage());

        return ErrorResponse.builder(ex, error).build();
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
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.UNAUTHORIZED);
        error.setDetail(ex.getMessage());
        error.setType(MvcUriComponentsBuilder.fromController(ErrorController.class).pathSegment("error", "expired-token").build().toUri());
        error.setTitle("The token has expired");

        return ErrorResponse.builder(ex, error).build();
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
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        error.setDetail("Username " + ex.getUser().getUsername() + " already exists in the database.");
        error.setType(MvcUriComponentsBuilder.fromController(ErrorController.class).pathSegment("error", "duplicated-user").build().toUri());
        error.setTitle("User already exists!");

        return ErrorResponse.builder(ex, error).build();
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
        ProblemDetail error = ProblemDetail.forStatus(HttpStatus.UNAUTHORIZED);
        error.setDetail("Refresh token " + ex.getToken() + " is invalid");
        error.setType(MvcUriComponentsBuilder.fromController(ErrorController.class).pathSegment("error", "refresh-token-user").build().toUri());
        error.setTitle("Invalid refresh token!");

        return ErrorResponse.builder(ex, error).build();
    }
}
