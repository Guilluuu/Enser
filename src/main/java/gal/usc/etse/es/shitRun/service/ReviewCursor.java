package gal.usc.etse.es.shitRun.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;

// Versioned, opaque boundary scoped to a toilet; no database lookup is needed to resume it.
record ReviewCursor(UUID toiletId, LocalDateTime createdAt, UUID id) {
    String encode() {
        String value = "1|" + toiletId + "|" + createdAt + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    static ReviewCursor decode(String value, UUID toiletId) {
        try {
            if (value.length() > 256 || !value.matches("[A-Za-z0-9_-]+")) {
                throw new IllegalArgumentException();
            }
            String[] parts = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8).split("\\|", -1);
            if (parts.length != 4 || !parts[0].equals("1")) {
                throw new IllegalArgumentException();
            }
            ReviewCursor cursor = new ReviewCursor(UUID.fromString(parts[1]),
                    LocalDateTime.parse(parts[2]), UUID.fromString(parts[3]));
            if (!cursor.toiletId().equals(toiletId) || !cursor.encode().equals(value)) {
                throw new IllegalArgumentException();
            }
            return cursor;
        } catch (IllegalArgumentException | java.time.format.DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El cursor de opiniones no es válido.");
        }
    }
}
