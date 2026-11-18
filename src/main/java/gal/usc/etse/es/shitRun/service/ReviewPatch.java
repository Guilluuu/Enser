package gal.usc.etse.es.shitRun.service;

import com.github.fge.jsonpatch.JsonPatch;
import com.github.fge.jsonpatch.JsonPatchException;
import gal.usc.etse.es.shitRun.exception.InvalidReviewPatchException;
import gal.usc.etse.es.shitRun.model.dto.ReviewDto;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ReviewPatch {
    private static final Set<String> SCORES = Set.of("stars", "smellScore", "cleanScore");
    private static final Set<String> FLAGS = Set.of("hasPaper", "isAccessible", "hasMirror", "hasDryer",
            "hasShowers", "hasDiaperTable", "hasBenches");

    // json-patch 1.13 uses Jackson 2; keep its trees isolated from Spring's Jackson 3 mapper.
    private static final com.fasterxml.jackson.databind.ObjectMapper PATCH_MAPPER =
            new com.fasterxml.jackson.databind.ObjectMapper();

    private final ObjectMapper mapper;
    private final Validator validator;

    public ReviewDto apply(JsonNode operations, ReviewDto original) {
        if (operations == null || !operations.isArray()) {
            throw new InvalidReviewPatchException("El parche debe ser un array de operaciones JSON-Patch.");
        }
        for (JsonNode operation : operations) {
            validatePath(operation.path("path"));
            String op = operation.path("op").asString("");
            if (op.equals("move") || op.equals("copy")) {
                validatePath(operation.path("from"));
            }
        }

        try {
            JsonPatch patch = JsonPatch.fromJson(PATCH_MAPPER.readTree(operations.toString()));
            com.fasterxml.jackson.databind.JsonNode document =
                    PATCH_MAPPER.readTree(mapper.writeValueAsString(original));
            com.fasterxml.jackson.databind.JsonNode patched = patch.apply(document);
            validateTypes(patched);
            ReviewDto result = mapper.readValue(patched.toString(), ReviewDto.class);
            var violations = validator.validate(result);
            if (!violations.isEmpty()) {
                throw new InvalidReviewPatchException(violations.stream()
                        .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                        .sorted().collect(Collectors.joining("; ")));
            }
            return result;
        } catch (IOException | JsonPatchException | JacksonException | IllegalArgumentException ex) {
            throw new InvalidReviewPatchException("El parche contiene una operación o un valor no válido.");
        }
    }

    private void validatePath(JsonNode path) {
        if (!path.isString() || !path.asString().startsWith("/")) {
            throw new InvalidReviewPatchException("Cada operación debe indicar una ruta editable válida.");
        }
        String field = path.asString().substring(1);
        if (!SCORES.contains(field) && !FLAGS.contains(field) && !field.equals("opinionText")) {
            throw new InvalidReviewPatchException("El parche solo puede acceder a los campos editables de la reseña.");
        }
    }

    private void validateTypes(com.fasterxml.jackson.databind.JsonNode document) {
        // Validate before binding so Jackson cannot turn missing/null flags into false or coerce strings to scores.
        for (String field : SCORES) {
            var value = document.path(field);
            if (!value.isIntegralNumber() || !value.canConvertToInt()) {
                throw new InvalidReviewPatchException(field + " debe ser un entero y no puede eliminarse.");
            }
        }
        for (String field : FLAGS) {
            if (!document.path(field).isBoolean()) {
                throw new InvalidReviewPatchException(field + " debe ser booleano y no puede eliminarse.");
            }
        }
        var text = document.path("opinionText");
        if (!text.isMissingNode() && !text.isNull() && !text.isTextual()) {
            throw new InvalidReviewPatchException("opinionText debe ser texto o null.");
        }
    }
}
