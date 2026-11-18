package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.event.ReviewCreatedEvent;
import gal.usc.etse.es.shitRun.exception.DuplicateReviewException;
import gal.usc.etse.es.shitRun.exception.ReviewNotFoundException;
import gal.usc.etse.es.shitRun.model.dto.ReviewDto;
import gal.usc.etse.es.shitRun.model.dto.ReviewCursorPage;
import gal.usc.etse.es.shitRun.model.entity.Review;
import gal.usc.etse.es.shitRun.model.entity.Toilet;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.repository.ReviewRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReviewService {
    private final ReviewRepository reviewRepository;
    private final ToiletService toiletService;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ReviewPatch reviewPatch;

    @Transactional
    public ReviewDto create(UUID toiletId, ReviewDto dto, UUID userId) {
        // Lock order: author, toilet, then the newly inserted review.
        User user = userRepository.findByUuidForUpdate(userId)
                .orElseThrow(() -> new UsernameNotFoundException(userId.toString()));
        if (reviewRepository.existsByUserUuidAndToiletId(userId, toiletId)) {
            throw new DuplicateReviewException(userId, toiletId);
        }

        Toilet toilet = toiletService.lockEntity(toiletId);

        Review review = new Review()
                .setUser(user)
                .setToilet(toilet)
                .setCreatedAt(LocalDateTime.now());

        applyEditableFields(review, dto);
        Review saved = reviewRepository.save(review);

        // Recalcular estadísticas del baño
        toiletService.recalculateStats(toiletId);

        eventPublisher.publishEvent(new ReviewCreatedEvent(saved.getId(), userId));

        return ReviewDto.from(saved);
    }

    @Transactional
    public ReviewDto update(UUID id, ReviewDto dto, UUID userId) {
        return update(getOwnedReview(id, userId), dto);
    }

    @Transactional
    public ReviewDto patch(UUID id, JsonNode operations, UUID userId) {
        Review review = getOwnedReview(id, userId);
        ReviewDto patched = reviewPatch.apply(operations, ReviewDto.from(review));
        return update(review, patched);
    }

    private Review getOwnedReview(UUID id, UUID userId) {
        Review review = reviewRepository.findByIdForUpdate(id).orElseThrow(() -> new ReviewNotFoundException(id));
        if (!review.getUser().getUuid().equals(userId)) {
            throw new AccessDeniedException("Solo puedes editar tus propias reseñas.");
        }
        return review;
    }

    private ReviewDto update(Review review, ReviewDto dto) {
        toiletService.lockEntity(review.getToilet().getId());
        applyEditableFields(review, dto);
        Review saved = reviewRepository.save(review);
        toiletService.recalculateStats(review.getToilet().getId());
        return ReviewDto.from(saved);
    }

    // Explicit allowlist: identity, owner, toilet and creation date never come from the request.
    private void applyEditableFields(Review review, ReviewDto dto) {
        review
                .setStars(dto.stars())
                .setOpinionText(dto.opinionText())
                .setHasPaper(dto.hasPaper())
                .setAccessible(dto.isAccessible())
                .setSmellScore(dto.smellScore())
                .setCleanScore(dto.cleanScore())
                .setHasMirror(dto.hasMirror())
                .setHasDryer(dto.hasDryer())
                .setHasShowers(dto.hasShowers())
                .setHasDiaperTable(dto.hasDiaperTable())
                .setHasBenches(dto.hasBenches());
    }

    public Page<ReviewDto> getByToilet(UUID toiletId, Pageable pageable) {
        return reviewRepository.findByToiletId(toiletId, pageable).map(ReviewDto::from);
    }

    @Transactional(readOnly = true)
    public ReviewCursorPage getByToiletCursor(UUID toiletId, @Nullable String cursor, int size) {
        if (size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El tamaño debe estar entre 1 y 100.");
        }
        List<Review> rows;
        if (cursor == null) {
            rows = reviewRepository.findLatestByToiletId(toiletId, Limit.of(size + 1));
        } else {
            ReviewCursor boundary = ReviewCursor.decode(cursor, toiletId);
            rows = reviewRepository.findAfterByToiletId(toiletId, boundary.createdAt(), boundary.id(), Limit.of(size + 1));
        }
        boolean hasMore = rows.size() > size;
        List<ReviewDto> content = rows.stream().limit(size).map(ReviewDto::from).toList();
        String nextCursor = null;
        if (hasMore) {
            ReviewDto last = content.getLast();
            nextCursor = new ReviewCursor(toiletId, last.createdAt(), last.id()).encode();
        }
        return new ReviewCursorPage(content, nextCursor, hasMore);
    }

    public List<ReviewDto> getByUser(UUID userId) {
        return reviewRepository.findByUserUuid(userId).stream().map(ReviewDto::from).toList();
    }

    public ReviewDto getById(UUID id) {
        return reviewRepository.findById(id).map(ReviewDto::from).orElseThrow(() -> new ReviewNotFoundException(id));
    }
}
