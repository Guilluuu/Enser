package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.event.ReviewCreatedEvent;
import gal.usc.etse.es.shitRun.exception.DuplicateReviewException;
import gal.usc.etse.es.shitRun.exception.ReviewNotFoundException;
import gal.usc.etse.es.shitRun.model.dto.ReviewDto;
import gal.usc.etse.es.shitRun.model.entity.Review;
import gal.usc.etse.es.shitRun.model.entity.Toilet;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.repository.ReviewRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReviewServiceTest {
    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final ToiletService toilets = mock(ToiletService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ReviewPatch patch = mock(ReviewPatch.class);
    private final ReviewService service = new ReviewService(reviews, toilets, users, events, patch);
    private final JsonNode patchOperations = new ObjectMapper().createArrayNode();
    private final UUID userId = UUID.randomUUID();
    private final UUID toiletId = UUID.randomUUID();
    private final UUID reviewId = UUID.randomUUID();
    private Review review;

    @BeforeEach
    void setup() {
        review = new Review().setId(reviewId)
                .setUser(new User().setUuid(userId).setUsername("owner"))
                .setToilet(new Toilet().setId(toiletId))
                .setCreatedAt(LocalDateTime.of(2025, 1, 2, 12, 0))
                .setStars(1).setSmellScore(1).setCleanScore(1);
    }

    private ReviewDto input() {
        // Deliberately supply forged read-only fields: none may be copied.
        return new ReviewDto(UUID.randomUUID(), UUID.randomUUID(), "forged", UUID.randomUUID(),
                5, "Actualizada", true, true, 3, 4, true, true, true, true, true, LocalDateTime.now());
    }

    @Test
    void updatesOwnReviewAndPreservesIdentity() {
        when(reviews.findByIdForUpdate(reviewId)).thenReturn(Optional.of(review));
        when(reviews.save(review)).thenReturn(review);
        when(patch.apply(eq(patchOperations), any())).thenReturn(input());
        ReviewDto result = service.patch(reviewId, patchOperations, userId);
        assertAll(
                () -> assertEquals(reviewId, result.id()),
                () -> assertEquals(userId, result.userId()),
                () -> assertEquals("owner", result.username()),
                () -> assertEquals(toiletId, result.toiletId()),
                () -> assertEquals(LocalDateTime.of(2025, 1, 2, 12, 0), result.createdAt()),
                () -> assertEquals(5, result.stars()),
                () -> assertEquals("Actualizada", result.opinionText()),
                () -> assertEquals(3, result.smellScore()),
                () -> assertEquals(4, result.cleanScore()),
                () -> assertTrue(result.hasPaper() && result.isAccessible() && result.hasMirror()
                        && result.hasDryer() && result.hasShowers() && result.hasDiaperTable() && result.hasBenches())
        );
        var order = inOrder(reviews, toilets);
        order.verify(reviews).save(review);
        order.verify(toilets).recalculateStats(toiletId);
        verifyNoInteractions(events, users);
    }

    @Test
    void canClearEveryBooleanAndOpinionOnUpdate() {
        review.setHasPaper(true).setAccessible(true).setHasMirror(true).setHasDryer(true)
                .setHasShowers(true).setHasDiaperTable(true).setHasBenches(true).setOpinionText("Old opinion");
        when(reviews.findByIdForUpdate(reviewId)).thenReturn(Optional.of(review));
        when(reviews.save(review)).thenReturn(review);
        ReviewDto cleared = new ReviewDto(null, null, null, null, 2, "", false, false,
                2, 3, false, false, false, false, false, null);
        when(patch.apply(eq(patchOperations), any())).thenReturn(cleared);
        ReviewDto result = service.patch(reviewId, patchOperations, userId);
        assertEquals("", result.opinionText());
        assertFalse(result.hasPaper() || result.isAccessible() || result.hasMirror() || result.hasDryer()
                || result.hasShowers() || result.hasDiaperTable() || result.hasBenches());
        verify(toilets).recalculateStats(toiletId);
        verifyNoInteractions(events);
    }

    @Test
    void rejectsAnotherUsersReviewBeforeChangingAnything() {
        when(reviews.findByIdForUpdate(reviewId)).thenReturn(Optional.of(review));
        assertThrows(AccessDeniedException.class, () -> service.patch(reviewId, patchOperations, UUID.randomUUID()));
        assertEquals(1, review.getStars());
        verify(reviews, never()).save(any());
        verifyNoInteractions(patch, toilets, users, events);
    }

    @Test
    void rejectsMissingReview() {
        when(reviews.findByIdForUpdate(reviewId)).thenReturn(Optional.empty());
        assertThrows(ReviewNotFoundException.class, () -> service.patch(reviewId, patchOperations, userId));
        verify(reviews, never()).save(any());
        verifyNoInteractions(patch, toilets, users, events);
    }

    @Test
    void editingNeverAwardsPointsOrAchievements() {
        when(reviews.findByIdForUpdate(reviewId)).thenReturn(Optional.of(review));
        when(reviews.save(review)).thenReturn(review);
        when(patch.apply(eq(patchOperations), any())).thenReturn(input());
        service.patch(reviewId, patchOperations, userId);
        service.patch(reviewId, patchOperations, userId);
        verifyNoInteractions(events);
    }

    @Test
    void publishesAfterSavingAndRecalculatingStatsAndRejectsDuplicate() {
        when(reviews.existsByUserUuidAndToiletId(userId, toiletId)).thenReturn(false, true);
        when(toilets.lockEntity(toiletId)).thenReturn(review.getToilet());
        when(users.findByUuidForUpdate(userId)).thenReturn(Optional.of(review.getUser()));
        when(reviews.save(any())).thenAnswer(invocation -> invocation.<Review>getArgument(0).setId(reviewId));
        service.create(toiletId, input(), userId);
        var locks = inOrder(users, reviews, toilets, events);
        locks.verify(users).findByUuidForUpdate(userId);
        locks.verify(reviews).existsByUserUuidAndToiletId(userId, toiletId);
        locks.verify(toilets).lockEntity(toiletId);
        locks.verify(reviews).save(any());
        locks.verify(toilets).recalculateStats(toiletId);
        locks.verify(events).publishEvent(new ReviewCreatedEvent(reviewId, userId));
        assertThrows(DuplicateReviewException.class, () -> service.create(toiletId, input(), userId));
        verify(reviews, times(1)).save(any());
        verify(toilets, times(1)).recalculateStats(toiletId);
        verifyNoMoreInteractions(events);
    }
}
