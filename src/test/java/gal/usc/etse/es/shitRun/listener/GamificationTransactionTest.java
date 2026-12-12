package gal.usc.etse.es.shitRun.listener;

import gal.usc.etse.es.shitRun.ShitRunApplication;
import gal.usc.etse.es.shitRun.exception.DuplicateReviewException;
import gal.usc.etse.es.shitRun.model.dto.ReviewDto;
import gal.usc.etse.es.shitRun.model.entity.Achievement;
import gal.usc.etse.es.shitRun.model.entity.Toilet;
import gal.usc.etse.es.shitRun.model.entity.ToiletImage;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.repository.*;
import gal.usc.etse.es.shitRun.service.*;
import gal.usc.etse.es.shitRun.service.GamificationService.Contribution;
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
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import tools.jackson.databind.ObjectMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@SpringJUnitConfig(GamificationTransactionTest.Config.class)
@EnabledIfEnvironmentVariable(named = "ENSER_TEST_DB_URL", matches = ".+")
class GamificationTransactionTest {
    @TempDir static Path uploads;
    @Autowired private ReviewService reviewService;
    @Autowired private ToiletImageService imageService;
    @Autowired private ToiletService toiletService;
    @Autowired private UserRepository users;
    @Autowired private ToiletRepository toilets;
    @Autowired private ReviewRepository reviews;
    @Autowired private ToiletImageRepository images;
    @Autowired private AchievementRepository achievements;
    @Autowired private UserAchievementRepository unlocked;
    @Autowired private ObjectMapper mapper;
    @Autowired private JpaTransactionManager transactionManager;
    @Autowired private ThreadPoolTaskExecutor thumbnailExecutor;
    @Autowired private ScheduledTaskHolder scheduledTasks;
    @MockitoSpyBean private GamificationService gamification;
    @MockitoSpyBean private ThumbnailService thumbnails;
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
        waitForThumbnails();
    }

    @Test
    void rewardFailureRollsBackReviewStatsPointsLevelAndAchievement() {
        var failure = failAfterReward(55, 1);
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
        var failure = failAfterReward(50, 0);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> imageService.upload(toiletId, userId, imageFile())));

        assertEquals(0, images.countByUserUuid(userId));
        assertEquals(filesBefore, uploadedFileCount());
        assertRewardState(45, 0, 0);
    }

    @Test
    void thumbnailsRunOnlyAfterCommitOnAnotherThread() throws Exception {
        var worker = new AtomicReference<Thread>();
        doAnswer(invocation -> {
            worker.set(Thread.currentThread());
            return invocation.callRealMethod();
        }).when(thumbnails).generate(any(UUID.class));

        var file = validImageFile();
        var dto = new TransactionTemplate(transactionManager).execute(status -> {
            var uploaded = assertDoesNotThrow(() -> imageService.upload(toiletId, userId, file));
            assertDoesNotThrow(this::waitForThumbnails);
            assertNull(worker.get());
            assertNull(imageService.getByToilet(toiletId).getFirst().thumbnailUrl());
            assertRewardState(50, 1, 0);
            return uploaded;
        });
        waitForThumbnails();

        assertNotNull(worker.get());
        assertNotSame(Thread.currentThread(), worker.get());
        assertNull(dto.thumbnailUrl());
        var listed = imageService.getByToilet(toiletId).getFirst();
        assertNotNull(listed.thumbnailUrl());
        Path thumbnail = uploads.resolve(Path.of(listed.thumbnailUrl()).getFileName());
        try (var input = imageService.loadImageAsResource(thumbnail.getFileName().toString()).getInputStream()) {
            var scaled = ImageIO.read(input);
            assertEquals(400, scaled.getWidth());
            assertEquals(150, scaled.getHeight());
        }
        assertArrayEquals(file.getBytes(), Files.readAllBytes(uploads.resolve(Path.of(dto.imageUrl()).getFileName())));

        var modified = Files.getLastModifiedTime(thumbnail);
        thumbnails.generate(dto.id());
        assertEquals(modified, Files.getLastModifiedTime(thumbnail));
    }

    @Test
    void explicitRollbackNeverDispatchesThumbnail() throws Exception {
        long filesBefore = uploadedFileCount();
        var dto = new TransactionTemplate(transactionManager).execute(status -> {
            var uploaded = assertDoesNotThrow(() -> imageService.upload(toiletId, userId, validImageFile()));
            status.setRollbackOnly();
            return uploaded;
        });
        waitForThumbnails();

        verify(thumbnails, never()).generate(dto.id());
        assertFalse(images.existsById(dto.id()));
        assertEquals(filesBefore, uploadedFileCount());
        assertRewardState(45, 0, 0);
    }

    @Test
    void thumbnailFailurePreservesOriginalAndPhotographerAchievement() throws Exception {
        if (achievements.findByName("PHOTOGRAPHER_5").isEmpty()) {
            achievements.save(new Achievement().setName("PHOTOGRAPHER_5"));
        }
        for (int i = 0; i < 4; i++) {
            images.save(new ToiletImage().setToilet(toilets.getReferenceById(toiletId))
                    .setUser(users.getReferenceById(userId)).setImageUrl("/images/existing-" + i + ".png"));
        }
        var broken = imageFile();
        var uploaded = imageService.upload(toiletId, userId, broken);
        waitForThumbnails();

        verify(thumbnails).generate(uploaded.id());
        assertThrows(IOException.class, () -> thumbnails.generate(uploaded.id()));
        assertArrayEquals(broken.getBytes(),
                Files.readAllBytes(uploads.resolve(Path.of(uploaded.imageUrl()).getFileName())));
        assertTrue(imageService.getByToilet(toiletId).stream().allMatch(dto -> dto.thumbnailUrl() == null));
        assertEquals(5, images.countByUserUuid(userId));
        assertRewardState(50, 1, 1);
    }

    @Test
    void unsupportedFormatIsListedWithItsOriginalUrl() throws Exception {
        // A valid 1 × 1 lossless WebP.
        byte[] webp = Base64.getDecoder().decode("UklGRhwAAABXRUJQVlA4TA8AAAAvAAAAAAcQ/Y/+ByKi/wEA");
        var file = new MockMultipartFile("file", "test.webp", "image/webp",
                webp);
        var uploaded = imageService.upload(toiletId, userId, file);
        waitForThumbnails();

        verify(thumbnails).generate(uploaded.id());
        var listed = imageService.getByToilet(toiletId).getFirst();
        assertEquals(uploaded.imageUrl(), listed.imageUrl());
        assertNull(listed.thumbnailUrl());
        assertArrayEquals(file.getBytes(),
                Files.readAllBytes(uploads.resolve(Path.of(listed.imageUrl()).getFileName())));
    }

    @Test
    void scheduledCrownRecalculationPersistsTheWinnerOfEachCity() {
        assertTrue(ShitRunApplication.class.isAnnotationPresent(EnableScheduling.class));
        String firstCity = "Santiago " + UUID.randomUUID();
        String secondCity = "Lugo " + UUID.randomUUID();
        var firstWinner = saveCandidate(firstCity, 4.9f, false);
        var firstLoser = saveCandidate(firstCity, 4.0f, true);
        var secondWinner = saveCandidate(secondCity, 3.5f, false);
        var secondLoser = saveCandidate(secondCity, 3.0f, false);

        assertEquals(firstLoser, toiletService.getToiletOfTheMonth(firstCity).orElseThrow().id());
        assertTrue(toiletService.getToiletOfTheMonth(secondCity).isEmpty());

        var task = scheduledTasks.getScheduledTasks().stream()
                .map(scheduled -> scheduled.getTask())
                .filter(candidate -> candidate.getRunnable().toString().endsWith(".recalculateAllGoldenCrowns"))
                .map(CronTask.class::cast)
                .findFirst().orElseThrow();
        assertEquals("0 0 0 1 * *", task.getExpression());
        assertEquals(LocalDateTime.of(2026, 12, 1, 0, 0),
                CronExpression.parse(task.getExpression()).next(LocalDateTime.of(2026, 11, 1, 0, 0)));
        task.getRunnable().run();

        assertTrue(toilets.findById(firstWinner).orElseThrow().isHasGoldenCrown());
        assertFalse(toilets.findById(firstLoser).orElseThrow().isHasGoldenCrown());
        assertTrue(toilets.findById(secondWinner).orElseThrow().isHasGoldenCrown());
        assertFalse(toilets.findById(secondLoser).orElseThrow().isHasGoldenCrown());
        assertEquals(firstWinner, toiletService.getToiletOfTheMonth(firstCity).orElseThrow().id());
        assertEquals(secondWinner, toiletService.getToiletOfTheMonth(secondCity).orElseThrow().id());

        toilets.save(toilets.findById(secondLoser).orElseThrow().setAverageStars(5.0f));
        assertEquals(secondWinner, toiletService.getToiletOfTheMonth(secondCity).orElseThrow().id());
    }

    private UUID saveCandidate(String city, float stars, boolean crown) {
        return toilets.save(new Toilet().setLatitude(BigDecimal.ONE).setLongitude(BigDecimal.ONE)
                .setCity(city).setAverageStars(stars).setHasGoldenCrown(crown)).getId();
    }

    private void waitForThumbnails() throws Exception {
        thumbnailExecutor.submit(() -> {}).get(10, TimeUnit.SECONDS);
    }

    private MockMultipartFile validImageFile() throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1200, 450, BufferedImage.TYPE_INT_ARGB), "png", bytes);
        return new MockMultipartFile("file", "test.png", "image/png", bytes.toByteArray());
    }

    private IllegalStateException failAfterReward(int points, int achievementCount) {
        var failure = new IllegalStateException("reward failure");
        doAnswer(invocation -> {
            invocation.callRealMethod();
            assertRewardState(points, 1, achievementCount);
            throw failure;
        }).when(gamification).rewardContribution(eq(userId), any(Contribution.class));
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
    @EnableAsync
    @EnableScheduling
    @Import({ReviewService.class, ToiletService.class, ToiletImageService.class, ReviewPatch.class,
            GamificationService.class, GamificationEventListener.class, ThumbnailService.class, ThumbnailEventListener.class})
    static class Config {
        @Bean
        LocalContainerEntityManagerFactoryBean entityManagerFactory() {
            String url = System.getenv("ENSER_TEST_DB_URL");
            assertTrue(url.matches("jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/enser_cursor_test(\\?.*)?"),
                    "Only a disposable local enser_cursor_test database is allowed");
            String schema = "gamification_" + UUID.randomUUID().toString().replace("-", "");
            var factory = new LocalContainerEntityManagerFactoryBean();
            factory.setDataSource(new DriverManagerDataSource(url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema));
            factory.setPackagesToScan(User.class.getPackageName());
            factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            factory.setJpaPropertyMap(Map.of(
                    "hibernate.hbm2ddl.auto", "create-drop",
                    "hibernate.default_schema", schema,
                    "hibernate.hbm2ddl.create_namespaces", "true"));
            return factory;
        }

        @Bean JpaTransactionManager transactionManager(jakarta.persistence.EntityManagerFactory factory) {
            return new JpaTransactionManager(factory);
        }

        @Bean ThreadPoolTaskExecutor thumbnailExecutor() {
            var executor = new ThreadPoolTaskExecutor();
            executor.setThreadNamePrefix("thumbnail-test-");
            return executor;
        }

        @Bean static DefaultConversionService conversionService() { return new DefaultConversionService(); }
        @Bean LocalValidatorFactoryBean validator() { return new LocalValidatorFactoryBean(); }
        @Bean ObjectMapper mapper() { return new ObjectMapper(); }
    }
}
