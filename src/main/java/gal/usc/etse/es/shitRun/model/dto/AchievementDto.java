package gal.usc.etse.es.shitRun.model.dto;

import gal.usc.etse.es.shitRun.model.entity.Achievement;

public record AchievementDto(
        Integer id,
        String name,
        String description,
        String iconUrl
) {
    public static AchievementDto from(Achievement achievement) {
        return new AchievementDto(
                achievement.getId(),
                achievement.getName(),
                achievement.getDescription(),
                achievement.getIconUrl()
        );
    }
}
