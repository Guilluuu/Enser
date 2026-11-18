package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.repository.ReviewRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReviewCursorTest {
    private final UUID toiletId = UUID.randomUUID();
    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final ReviewService service = new ReviewService(reviews, mock(ToiletService.class),
            mock(UserRepository.class), mock(ApplicationEventPublisher.class), mock(ReviewPatch.class));

    @Test
    void roundTripsFullTimestampPrecisionAndUuid() {
        var boundary = new ReviewCursor(toiletId, LocalDateTime.of(2026, 10, 28, 12, 30, 1, 123456789),
                UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff"));
        assertEquals(boundary, ReviewCursor.decode(boundary.encode(), toiletId));
        assertFalse(boundary.encode().contains("="));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "not-a-cursor", "%%%", "eA==", "é", "eA"})
    void rejectsMalformedCursorsBeforeQuerying(String cursor) {
        assertBadCursor(cursor);
    }

    @Test
    void rejectsWrongVersionFieldsDateUuidScopeAndOversizedInput() {
        String date = "2026-10-28T12:00";
        String id = UUID.randomUUID().toString();
        for (String value : new String[]{"2|" + toiletId + "|" + date + "|" + id,
                "1|" + toiletId + "|bad-date|" + id,
                "1|" + toiletId + "|" + date + "|bad-uuid",
                "1|" + toiletId + "|" + date + "|1-1-1-1-1",
                "1|" + toiletId + "|" + date + "|" + id + "|extra",
                "1|" + UUID.randomUUID() + "|" + date + "|" + id}) {
            assertBadCursor(Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8)));
        }
        assertBadCursor("a".repeat(257));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 101, Integer.MAX_VALUE})
    void rejectsInvalidSizesBeforeQuerying(int size) {
        var error = assertThrows(ResponseStatusException.class, () -> service.getByToiletCursor(toiletId, null, size));
        assertEquals(400, error.getStatusCode().value());
        verifyNoInteractions(reviews);
    }

    private void assertBadCursor(String cursor) {
        var error = assertThrows(ResponseStatusException.class, () -> service.getByToiletCursor(toiletId, cursor, 10));
        assertEquals(400, error.getStatusCode().value());
        verifyNoInteractions(reviews);
    }
}
