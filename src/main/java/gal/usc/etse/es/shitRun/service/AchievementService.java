package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.model.dto.AchievementDto;
import gal.usc.etse.es.shitRun.model.dto.UserAchievementDto;
import gal.usc.etse.es.shitRun.repository.AchievementRepository;
import gal.usc.etse.es.shitRun.repository.UserAchievementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AchievementService {
    private final AchievementRepository achievementRepository;
    private final UserAchievementRepository userAchievementRepository;

    @Cacheable(cacheNames = "achievements", sync = true)
    public List<AchievementDto> getAll() {
        return achievementRepository.findAll().stream().map(AchievementDto::from).toList();
    }

    public List<UserAchievementDto> getByUser(UUID userId) {
        return userAchievementRepository.findByUserUuid(userId).stream().map(UserAchievementDto::from).toList();
    }
}
