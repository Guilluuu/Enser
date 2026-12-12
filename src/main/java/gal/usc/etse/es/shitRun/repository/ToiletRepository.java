package gal.usc.etse.es.shitRun.repository;

import gal.usc.etse.es.shitRun.model.entity.Toilet;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@NullMarked
@Repository
public interface ToiletRepository extends JpaRepository<Toilet, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Toilet e WHERE e.id = :id")
    Optional<Toilet> findByIdForUpdate(@Param("id") UUID id);

    Page<Toilet> findByCityIgnoreCase(String city, Pageable pageable);

    Page<Toilet> findByTierIgnoreCase(String tier, Pageable pageable);

    Page<Toilet> findByCityIgnoreCaseAndTierIgnoreCase(String city, String tier, Pageable pageable);

    @Query("SELECT t FROM Toilet t WHERE t.latitude BETWEEN :minLat AND :maxLat AND t.longitude BETWEEN :minLng AND :maxLng")
    List<Toilet> findInBoundingBox(
            @Param("minLat") BigDecimal minLat,
            @Param("maxLat") BigDecimal maxLat,
            @Param("minLng") BigDecimal minLng,
            @Param("maxLng") BigDecimal maxLng
    );

    // The Haversine term increases with great-circle distance. Rank by it directly.
    @Query(value = """
            SELECT t.* FROM {h-schema}toilets t
            ORDER BY
                power(sin(radians(t.latitude - :latitude) / 2), 2)
                + sin(radians(90 - abs(t.latitude))) * sin(radians(90 - abs(:latitude)))
                    * power(sin(radians(least(abs(t.longitude - :longitude),
                        360 - abs(t.longitude - :longitude))) / 2), 2),
                t.id
            LIMIT 1
            """, nativeQuery = true)
    Optional<Toilet> findNearest(@Param("latitude") BigDecimal latitude, @Param("longitude") BigDecimal longitude);

    @Query(value = "SELECT * FROM toilets t WHERE LOWER(t.city) = LOWER(:city) ORDER BY t.average_stars DESC LIMIT 1", nativeQuery = true)
    Optional<Toilet> findTopByCityIgnoreCase(@Param("city") String city);

    Optional<Toilet> findFirstByCityIgnoreCaseAndHasGoldenCrownTrueOrderByIdAsc(String city);

    @Query("SELECT DISTINCT t.city FROM Toilet t WHERE t.city IS NOT NULL")
    List<String> findDistinctCities();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Toilet t SET t.hasGoldenCrown = false WHERE LOWER(t.city) = LOWER(:city)")
    void removeAllGoldenCrownsByCity(@Param("city") String city);
}
