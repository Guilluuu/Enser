package gal.usc.etse.es.shitRun.service;

import com.github.benmanes.caffeine.cache.Caffeine;
import gal.usc.etse.es.shitRun.model.dto.AchievementDto;
import gal.usc.etse.es.shitRun.model.dto.UserAchievementDto;
import gal.usc.etse.es.shitRun.model.entity.Achievement;
import gal.usc.etse.es.shitRun.model.entity.UserAchievement;
import gal.usc.etse.es.shitRun.repository.AchievementRepository;
import gal.usc.etse.es.shitRun.repository.UserAchievementRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.cache.autoconfigure.CacheAutoConfiguration;
import org.springframework.boot.cache.autoconfigure.CacheManagerCustomizer;
import org.springframework.boot.cache.autoconfigure.CacheProperties;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.PropertySource;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AchievementServiceCacheTest {
    private AnnotationConfigApplicationContext context;
    private AchievementService service;
    private AchievementRepository achievements;
    private UserAchievementRepository userAchievements;
    private final Achievement achievement = new Achievement(1, "FIRST_REVIEW", "First review", "/first.png");

    @BeforeEach
    void setup() {
        // Load only caching and mocked repositories: no JPA, Redis or SQL initialization.
        context = new AnnotationConfigApplicationContext(CacheTestConfiguration.class);
        service = context.getBean(AchievementService.class);
        achievements = context.getBean(AchievementRepository.class);
        userAchievements = context.getBean(UserAchievementRepository.class);
    }

    @AfterEach
    void close() {
        context.close();
    }

    @Test
    void consecutiveCatalogueRequestsReadRepositoryOnceAndReturnAllFields() {
        when(achievements.findAll()).thenReturn(List.of(achievement));
        var expected = List.of(new AchievementDto(1, "FIRST_REVIEW", "First review", "/first.png"));

        assertEquals(expected, service.getAll());
        assertEquals(expected, service.getAll());

        verify(achievements, times(1)).findAll();
        verifyNoInteractions(userAchievements);
        assertEquals(List.of("achievements"),
                List.copyOf(context.getBean(CaffeineCacheManager.class).getCacheNames()));
    }

    @Test
    void catalogueExpiresFifteenMinutesAfterWriteEvenWhenReadInBetween() {
        var updated = new Achievement(1, "FIRST_REVIEW", "Updated description", "/first.png");
        when(achievements.findAll()).thenReturn(List.of(achievement)).thenReturn(List.of(updated));
        AtomicLong clock = context.getBean(AtomicLong.class);

        assertEquals(List.of(AchievementDto.from(achievement)), service.getAll());
        clock.set(Duration.ofMinutes(15).toNanos() - 1);
        assertEquals(List.of(AchievementDto.from(achievement)), service.getAll());
        verify(achievements, times(1)).findAll();

        clock.incrementAndGet();
        assertEquals(List.of(AchievementDto.from(updated)), service.getAll());
        assertEquals(List.of(AchievementDto.from(updated)), service.getAll());
        verify(achievements, times(2)).findAll();
    }

    @Test
    void unlockedAchievementsAreAlwaysReadFreshAndRemainSpecificToEachUser() {
        UUID firstUser = UUID.randomUUID();
        UUID secondUser = UUID.randomUUID();
        var unlocked = new UserAchievement().setAchievement(achievement)
                .setUnlockedAt(LocalDateTime.of(2026, 10, 28, 12, 0));
        when(userAchievements.findByUserUuid(firstUser)).thenReturn(List.of()).thenReturn(List.of(unlocked));
        when(userAchievements.findByUserUuid(secondUser)).thenReturn(List.of());

        assertEquals(List.of(), service.getByUser(firstUser));
        assertEquals(List.of(UserAchievementDto.from(unlocked)), service.getByUser(firstUser));
        assertEquals(List.of(), service.getByUser(secondUser));

        verify(userAchievements, times(2)).findByUserUuid(firstUser);
        verify(userAchievements).findByUserUuid(secondUser);
        verifyNoInteractions(achievements);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableCaching
    @Import({CacheAutoConfiguration.class, AchievementService.class})
    @PropertySource("classpath:application.properties")
    static class CacheTestConfiguration {
        @Bean
        AchievementRepository achievements() {
            return mock(AchievementRepository.class);
        }

        @Bean
        UserAchievementRepository userAchievements() {
            return mock(UserAchievementRepository.class);
        }

        @Bean
        AtomicLong clock() {
            return new AtomicLong();
        }

        @Bean
        CacheManagerCustomizer<CaffeineCacheManager> testClock(CacheProperties properties, AtomicLong clock) {
            // Preserve the production cache specification; only replace the clock to avoid sleeping.
            return manager -> manager.setCaffeine(Caffeine.from(properties.getCaffeine().getSpec()).ticker(clock::get));
        }
    }
}
