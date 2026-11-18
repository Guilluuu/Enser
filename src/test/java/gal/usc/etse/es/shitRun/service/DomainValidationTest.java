package gal.usc.etse.es.shitRun.service;

import gal.usc.etse.es.shitRun.model.dto.ToiletDto;
import gal.usc.etse.es.shitRun.repository.*;
import gal.usc.etse.es.shitRun.model.entity.User;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DomainValidationTest {
    @Test void rejectsInvalidCoordinatesAndMissingCityBeforePersistence() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var dto = new ToiletDto(null, BigDecimal.valueOf(91), BigDecimal.valueOf(181), "", null, null, null, false, null);
            assertEquals(3, factory.getValidator().validate(dto).size());
        }
        ToiletRepository toilets = mock(ToiletRepository.class);
        var service = new ToiletService(toilets, mock(ReviewRepository.class), mock(UserRepository.class));
        assertThrows(ResponseStatusException.class, () -> service.getInBoundingBox(BigDecimal.TEN, BigDecimal.ONE,
                BigDecimal.ZERO, BigDecimal.ONE));
        verifyNoInteractions(toilets);
    }
    @Test void awardsPointsUnderUserLockAndDerivesLevelFromTheUpdatedTotal() {
        UserRepository users = mock(UserRepository.class);
        UUID id = UUID.randomUUID();
        User user = new User().setUuid(id).setPoints(45);
        when(users.findByUuidForUpdate(id)).thenReturn(Optional.of(user));
        var service = new GamificationService(users, mock(ReviewRepository.class), mock(ToiletImageRepository.class),
                mock(AchievementRepository.class), mock(UserAchievementRepository.class));
        ReflectionTestUtils.setField(service, "pointsPerReview", 10);
        ReflectionTestUtils.setField(service, "pointsPerImage", 5);
        ReflectionTestUtils.setField(service, "levelThresholds", List.of(0, 50, 150));
        service.awardPoints(id, "REVIEW");
        service.awardPoints(id, "IMAGE");
        assertEquals(60, user.getPoints());
        assertEquals(1, user.getLevel());
        verify(users, times(2)).findByUuidForUpdate(id);
    }
}
