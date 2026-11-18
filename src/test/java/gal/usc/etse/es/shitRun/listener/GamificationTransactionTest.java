package gal.usc.etse.es.shitRun.listener;

import gal.usc.etse.es.shitRun.exception.DuplicateReviewException;
import gal.usc.etse.es.shitRun.model.dto.ReviewDto;
import gal.usc.etse.es.shitRun.model.entity.Achievement;
import gal.usc.etse.es.shitRun.model.entity.Toilet;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.repository.*;
import gal.usc.etse.es.shitRun.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doAnswer;

@SpringJUnitConfig(GamificationTransactionTest.Config.class)
@EnabledIfEnvironmentVariable(named = "ENSER_TEST_DB_URL", matches = ".+")
class GamificationTransactionTest {
    @TempDir static Path uploads;
    @Autowired private ReviewService reviewService;
    @Autowired private ToiletImageService imageService;
    @Autowired private UserRepository users;
    @Autowired private ToiletRepository toilets;
    @Autowired private ReviewRepository reviews;
    @Autowired private ToiletImageRepository images;
    @Autowired private AchievementRepository achievements;
    @Autowired private UserAchievementRepository unlocked;
    @Autowired private ObjectMapper mapper;
    @MockitoSpyBean private GamificationService gamification;
    private UUID userId;
    private UUID toiletId;

    @DynamicPropertySource
    static void imageDirectory(DynamicPropertyRegistry registry) {
        registry.add("app.images.upload-dir", () -> uploads.toString());
    }

    @BeforeEach
    void seed() {
        String username = UUID.randomUUID().toString();
        userId = users.save(new User().setUsername(username).setEmail(username + "@test.invalid")
                .setPassword("test-only").setCreatedAt(LocalDate.now()).setPoints(45)).getUuid();
        toiletId = toilets.save(new Toilet().setLatitude(BigDecimal.ONE).setLongitude(BigDecimal.ONE)).getId();
        if (achievements.findByName("FIRST_REVIEW").isEmpty()) {
            achievements.save(new Achievement().setName("FIRST_REVIEW"));
        }
    }

    @Test
    void creationAndUploadRewardOnceAndReviewEditsDoNotReward() throws Exception {
        var review = reviewService.create(toiletId, reviewInput(), userId);
        assertRewardState(55, 1, 1);
        assertThrows(DuplicateReviewException.class, () -> reviewService.create(toiletId, reviewInput(), userId));
        reviewService.update(review.id(), reviewInput(), userId);
        reviewService.patch(review.id(), mapper.readTree("""
                [{"op":"replace","path":"/opinionText","value":"Editada"}]
                """), userId);
        assertEquals("Editada", reviews.findById(review.id()).orElseThrow().getOpinionText());
        assertEquals(1, reviews.countByUserUuid(userId));
        assertRewardState(55, 1, 1);

        var image = imageService.upload(toiletId, userId, imageFile());
        assertTrue(images.existsById(image.id()));
        assertTrue(Files.isRegularFile(uploads.resolve(Path.of(image.imageUrl()).getFileName())));
        assertRewardState(60, 1, 1);
    }

    @Test
    void rewardFailureRollsBackReviewStatsPointsLevelAndAchievement() {
        var failure = failAfterCheckingAchievements(55, 1);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> reviewService.create(toiletId, reviewInput(), userId)));

        assertEquals(0, reviews.countByUserUuid(userId));
        var toilet = toilets.findById(toiletId).orElseThrow();
        assertEquals(0.0f, toilet.getAverageStars());
        assertEquals("BRONZE", toilet.getTier());
        assertRewardState(45, 0, 0);
    }

    @Test
    void rewardFailureRollsBackImageAndPointsAndRemovesFile() throws Exception {
        long filesBefore = uploadedFileCount();
        var failure = failAfterCheckingAchievements(50, 0);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> imageService.upload(toiletId, userId, imageFile())));

        assertEquals(0, images.countByUserUuid(userId));
        assertEquals(filesBefore, uploadedFileCount());
        assertRewardState(45, 0, 0);
    }

    private IllegalStateException failAfterCheckingAchievements(int points, int achievementCount) {
        var failure = new IllegalStateException("reward failure");
        doAnswer(invocation -> {
            invocation.callRealMethod();
            assertRewardState(points, 1, achievementCount);
            throw failure;
        }).when(gamification).checkAchievements(userId);
        return failure;
    }

    private void assertRewardState(int points, int level, int achievementCount) {
        User user = users.findById(userId).orElseThrow();
        assertEquals(points, user.getPoints());
        assertEquals(level, user.getLevel());
        assertEquals(achievementCount, unlocked.findByUserUuid(userId).size());
    }

    private long uploadedFileCount() throws Exception {
        try (var files = Files.list(uploads)) {
            return files.count();
        }
    }

    private ReviewDto reviewInput() {
        return new ReviewDto(null, null, null, null, 5, "Original", false, false, 3, 3,
                false, false, false, false, false, null);
    }

    private MockMultipartFile imageFile() {
        return new MockMultipartFile("file", "test.png", "image/png", new byte[]{(byte)137, 80, 78, 71, 13, 10, 26, 10});
    }

    @Configuration(proxyBeanMethods = false)
    @EnableJpaRepositories(basePackageClasses = UserRepository.class)
    @EnableTransactionManagement
    @Import({ReviewService.class, ToiletService.class, ToiletImageService.class, ReviewPatch.class,
            GamificationService.class, GamificationEventListener.class})
    static class Config {
        @Bean
        LocalContainerEntityManagerFactoryBean entityManagerFactory() {
            String url = System.getenv("ENSER_TEST_DB_URL");
            assertTrue(url.matches("jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/enser_cursor_test(\\?.*)?"),
                    "Only a disposable local enser_cursor_test database is allowed");
            var factory = new LocalContainerEntityManagerFactoryBean();
            factory.setDataSource(new DriverManagerDataSource(url));
            factory.setPackagesToScan(User.class.getPackageName());
            factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            factory.setJpaPropertyMap(Map.of(
                    "hibernate.hbm2ddl.auto", "create-drop",
                    "hibernate.default_schema", "gamification_" + UUID.randomUUID().toString().replace("-", ""),
                    "hibernate.hbm2ddl.create_namespaces", "true"));
            return factory;
        }

        @Bean JpaTransactionManager transactionManager(jakarta.persistence.EntityManagerFactory factory) {
            return new JpaTransactionManager(factory);
        }

        @Bean static DefaultConversionService conversionService() { return new DefaultConversionService(); }
        @Bean LocalValidatorFactoryBean validator() { return new LocalValidatorFactoryBean(); }
        @Bean ObjectMapper mapper() { return new ObjectMapper(); }
    }
}
