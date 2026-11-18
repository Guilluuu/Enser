package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.model.entity.Achievement;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.model.entity.UserAchievement;
import gal.usc.etse.es.shitRun.repository.AchievementRepository;
import gal.usc.etse.es.shitRun.repository.ReviewRepository;
import gal.usc.etse.es.shitRun.repository.ToiletImageRepository;
import gal.usc.etse.es.shitRun.repository.UserAchievementRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GamificationService {
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final ToiletImageRepository imageRepository;
    private final AchievementRepository achievementRepository;
    private final UserAchievementRepository userAchievementRepository;

    @Value("${app.gamification.points-per-review:10}")
    private int pointsPerReview;

    @Value("${app.gamification.points-per-image:5}")
    private int pointsPerImage;

    @Value("${app.gamification.level-thresholds:0,50,150,300,500,750,1000}")
    private List<Integer> levelThresholds;

    @Transactional
    public void awardPoints(UUID userId, String action) {
        User user = userRepository.findByUuidForUpdate(userId).orElseThrow();
        int pointsToAdd = switch (action) {
            case "REVIEW" -> pointsPerReview;
            case "IMAGE" -> pointsPerImage;
            default -> 0;
        };

        user.setPoints(user.getPoints() + pointsToAdd);
        user.setLevel(calculateLevel(user.getPoints()));
        userRepository.save(user);
    }

    public int calculateLevel(int points) {
        int level = 0;
        for (int i = 0; i < levelThresholds.size(); i++) {
            if (points >= levelThresholds.get(i)) {
                level = i;
            }
        }
        return level;
    }

    @Transactional
    public void checkAchievements(UUID userId) {
        userRepository.findByUuidForUpdate(userId).orElseThrow();
        long reviewCount = reviewRepository.countByUserUuid(userId);
        long imageCount = imageRepository.countByUserUuid(userId);
        long distinctCities = reviewRepository.countDistinctCitiesReviewedByUser(userId);

        tryUnlock(userId, "FIRST_REVIEW", reviewCount >= 1);
        tryUnlock(userId, "REVIEWER_10", reviewCount >= 10);
        tryUnlock(userId, "REVIEWER_50", reviewCount >= 50);
        tryUnlock(userId, "PHOTOGRAPHER_5", imageCount >= 5);
        tryUnlock(userId, "EXPLORER_5", distinctCities >= 5);
    }

    private void tryUnlock(UUID userId, String achievementName, boolean condition) {
        if (!condition) {
            return;
        }

        Achievement achievement = achievementRepository.findByName(achievementName).orElse(null);
        if (achievement == null) {
            return;
        }

        if (userAchievementRepository.existsByUserUuidAndAchievementId(userId, achievement.getId())) {
            return;
        }

        User user = userRepository.findByUuidForUpdate(userId).orElseThrow();
        UserAchievement ua = new UserAchievement()
                .setUser(user)
                .setAchievement(achievement)
                .setUnlockedAt(LocalDateTime.now());

        userAchievementRepository.save(ua);
    }
}
