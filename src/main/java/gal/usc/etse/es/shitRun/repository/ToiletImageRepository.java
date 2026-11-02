package gal.usc.etse.es.shitRun.repository;

import gal.usc.etse.es.shitRun.model.entity.ToiletImage;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@NullMarked
@Repository
public interface ToiletImageRepository extends JpaRepository<ToiletImage, UUID> {
    List<ToiletImage> findByToiletId(UUID toiletId);

    long countByUserUuid(UUID userId);
}
