package gal.usc.etse.es.shitRun.repository;

import gal.usc.etse.es.shitRun.model.entity.UserAchievement;
import gal.usc.etse.es.shitRun.model.entity.UserAchievementId;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@NullMarked
@Repository
public interface UserAchievementRepository extends JpaRepository<UserAchievement, UserAchievementId> {
    List<UserAchievement> findByUserUuid(UUID userId);

    boolean existsByUserUuidAndAchievementId(UUID userId, Integer achievementId);
}
