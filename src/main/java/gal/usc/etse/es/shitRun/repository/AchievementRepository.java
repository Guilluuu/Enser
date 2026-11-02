package gal.usc.etse.es.shitRun.repository;

import gal.usc.etse.es.shitRun.model.entity.Achievement;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@NullMarked
@Repository
public interface AchievementRepository extends JpaRepository<Achievement, Integer> {
    Optional<Achievement> findByName(String name);
}
