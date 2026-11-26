package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.model.dto.CreateToiletRequest;
import gal.usc.etse.es.shitRun.model.entity.Achievement;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.model.entity.UserAchievement;
import gal.usc.etse.es.shitRun.repository.*;
import gal.usc.etse.es.shitRun.service.GamificationService.Contribution;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DomainValidationTest {
    @Test void rejectsInvalidCoordinatesAndMissingCityBeforePersistence() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var request = new CreateToiletRequest(BigDecimal.valueOf(91), BigDecimal.valueOf(181), "");
            assertEquals(3, factory.getValidator().validate(request).size());
        }
        ToiletRepository toilets = mock(ToiletRepository.class);
        var service = new ToiletService(toilets, mock(ReviewRepository.class), mock(UserRepository.class));
        assertThrows(ResponseStatusException.class, () -> service.getInBoundingBox(BigDecimal.TEN, BigDecimal.ONE,
                BigDecimal.ZERO, BigDecimal.ONE));
        verifyNoInteractions(toilets);
    }
    @Test void awardsPointsAndUnlocksAchievementsUsingTheSameUserLock() {
        UserRepository users = mock(UserRepository.class);
        ReviewRepository reviews = mock(ReviewRepository.class);
        AchievementRepository catalogue = mock(AchievementRepository.class);
        UserAchievementRepository unlocked = mock(UserAchievementRepository.class);
        UUID id = UUID.randomUUID();
        User user = new User().setUuid(id).setPoints(45);
        Achievement firstReview = new Achievement().setId(1).setName("FIRST_REVIEW");
        when(users.findByUuidForUpdate(id)).thenReturn(Optional.of(user));
        when(reviews.countByUserUuid(id)).thenReturn(1L);
        when(catalogue.findByName("FIRST_REVIEW")).thenReturn(Optional.of(firstReview));
        when(unlocked.existsByUserUuidAndAchievementId(id, 1)).thenReturn(false, true);
        var service = new GamificationService(users, reviews, mock(ToiletImageRepository.class), catalogue, unlocked);
        ReflectionTestUtils.setField(service, "pointsPerReview", 10);
        ReflectionTestUtils.setField(service, "pointsPerImage", 5);
        ReflectionTestUtils.setField(service, "levelThresholds", List.of(0, 50, 150));
        service.rewardContribution(id, Contribution.REVIEW);
        service.rewardContribution(id, Contribution.IMAGE);
        assertEquals(60, user.getPoints());
        assertEquals(1, user.getLevel());
        verify(users, times(2)).findByUuidForUpdate(id);
        var saved = ArgumentCaptor.forClass(UserAchievement.class);
        verify(unlocked).save(saved.capture());
        assertSame(user, saved.getValue().getUser());
        assertSame(firstReview, saved.getValue().getAchievement());
    }
}
