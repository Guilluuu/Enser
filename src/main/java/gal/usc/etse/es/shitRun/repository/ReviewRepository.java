package gal.usc.etse.es.shitRun.repository;

import gal.usc.etse.es.shitRun.model.entity.Review;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@NullMarked
@Repository
public interface ReviewRepository extends JpaRepository<Review, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Review e WHERE e.id = :id")
    Optional<Review> findByIdForUpdate(@Param("id") UUID id);

    Page<Review> findByToiletId(UUID toiletId, Pageable pageable);

    @Query("SELECT r FROM Review r JOIN FETCH r.user WHERE r.toilet.id = :toiletId ORDER BY r.createdAt DESC, r.id DESC")
    List<Review> findLatestByToiletId(@Param("toiletId") UUID toiletId, Limit limit);

    @Query("""
            SELECT r FROM Review r JOIN FETCH r.user WHERE r.toilet.id = :toiletId
            AND (r.createdAt < :createdAt OR (r.createdAt = :createdAt AND r.id < :id))
            ORDER BY r.createdAt DESC, r.id DESC
            """)
    List<Review> findAfterByToiletId(@Param("toiletId") UUID toiletId,
                                   @Param("createdAt") LocalDateTime createdAt,
                                   @Param("id") UUID id, Limit limit);

    List<Review> findByUserUuid(UUID userId);

    long countByUserUuid(UUID userId);

    boolean existsByUserUuidAndToiletId(UUID userId, UUID toiletId);

    @Query("SELECT AVG(r.stars) FROM Review r WHERE r.toilet.id = :toiletId")
    Optional<Double> averageStarsByToiletId(@Param("toiletId") UUID toiletId);

    @Query("SELECT COUNT(DISTINCT r.toilet.city) FROM Review r WHERE r.user.uuid = :userId AND r.toilet.city IS NOT NULL")
    long countDistinctCitiesReviewedByUser(@Param("userId") UUID userId);
}
