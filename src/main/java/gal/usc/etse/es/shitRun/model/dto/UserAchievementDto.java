package gal.usc.etse.es.shitRun.model.dto;

import gal.usc.etse.es.shitRun.model.entity.UserAchievement;

import java.time.LocalDateTime;

public record UserAchievementDto(
        AchievementDto achievement,
        LocalDateTime unlockedAt
) {
    public static UserAchievementDto from(UserAchievement ua) {
        return new UserAchievementDto(
                AchievementDto.from(ua.getAchievement()),
                ua.getUnlockedAt()
        );
    }
}
