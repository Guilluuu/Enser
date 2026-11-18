package gal.usc.etse.es.shitRun.service;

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
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReviewServiceTest {
    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final ToiletService toilets = mock(ToiletService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final GamificationService gamification = mock(GamificationService.class);
    private final ReviewService service = new ReviewService(reviews, toilets, users, gamification, mock(ReviewPatch.class));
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
        ReviewDto result = service.update(reviewId, input(), userId);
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
        verifyNoInteractions(gamification, users);
    }

    @Test
    void canClearEveryBooleanAndOpinionOnUpdate() {
        review.setHasPaper(true).setAccessible(true).setHasMirror(true).setHasDryer(true)
                .setHasShowers(true).setHasDiaperTable(true).setHasBenches(true).setOpinionText("Old opinion");
        when(reviews.findByIdForUpdate(reviewId)).thenReturn(Optional.of(review));
        when(reviews.save(review)).thenReturn(review);
        ReviewDto cleared = new ReviewDto(null, null, null, null, 2, "", false, false,
                2, 3, false, false, false, false, false, null);
        ReviewDto result = service.update(reviewId, cleared, userId);
        assertEquals("", result.opinionText());
        assertFalse(result.hasPaper() || result.isAccessible() || result.hasMirror() || result.hasDryer()
                || result.hasShowers() || result.hasDiaperTable() || result.hasBenches());
        verify(toilets).recalculateStats(toiletId);
        verifyNoInteractions(gamification);
    }

    @Test
    void rejectsAnotherUsersReviewBeforeChangingAnything() {
        when(reviews.findByIdForUpdate(reviewId)).thenReturn(Optional.of(review));
        assertThrows(AccessDeniedException.class, () -> service.update(reviewId, input(), UUID.randomUUID()));
        assertEquals(1, review.getStars());
        verify(reviews, never()).save(any());
        verifyNoInteractions(toilets, users, gamification);
    }

    @Test
    void rejectsMissingReview() {
        when(reviews.findByIdForUpdate(reviewId)).thenReturn(Optional.empty());
        assertThrows(ReviewNotFoundException.class, () -> service.update(reviewId, input(), userId));
        verify(reviews, never()).save(any());
        verifyNoInteractions(toilets, users, gamification);
    }

    @Test
    void editingNeverAwardsPointsOrAchievements() {
        when(reviews.findByIdForUpdate(reviewId)).thenReturn(Optional.of(review));
        when(reviews.save(review)).thenReturn(review);
        service.update(reviewId, input(), userId);
        service.update(reviewId, input(), userId);
        verifyNoInteractions(gamification);
    }

    @Test
    void creationAwardsPointsOnlyOnceAndRejectsSecondCreation() {
        when(reviews.existsByUserUuidAndToiletId(userId, toiletId)).thenReturn(false, true);
        when(toilets.lockEntity(toiletId)).thenReturn(review.getToilet());
        when(users.findByUuidForUpdate(userId)).thenReturn(Optional.of(review.getUser()));
        when(reviews.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        service.create(toiletId, input(), userId);
        var locks = inOrder(users, reviews, toilets);
        locks.verify(users).findByUuidForUpdate(userId);
        locks.verify(reviews).existsByUserUuidAndToiletId(userId, toiletId);
        locks.verify(toilets).lockEntity(toiletId);
        locks.verify(reviews).save(any());
        assertThrows(DuplicateReviewException.class, () -> service.create(toiletId, input(), userId));
        verify(reviews, times(1)).save(any());
        verify(toilets, times(1)).recalculateStats(toiletId);
        verify(gamification, times(1)).awardPoints(userId, "REVIEW");
        verify(gamification, times(1)).checkAchievements(userId);
    }
}
