package gal.usc.etse.es.shitRun.repository;

import gal.usc.etse.es.shitRun.model.dto.ReviewCursorPage;
import gal.usc.etse.es.shitRun.model.dto.ReviewDto;
import gal.usc.etse.es.shitRun.model.entity.*;
import gal.usc.etse.es.shitRun.service.ReviewService;
import gal.usc.etse.es.shitRun.service.ReviewPatch;
import gal.usc.etse.es.shitRun.service.ToiletService;
import jakarta.persistence.EntityManager;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

// Opt in with ENSER_TEST_DB_URL pointing to a disposable local PostgreSQL database named enser_cursor_test.
// Uses a unique schema and never loads application.properties or application seed scripts.
@EnabledIfEnvironmentVariable(named = "ENSER_TEST_DB_URL", matches = ".+")
class ReviewCursorPaginationTest {
    private static SessionFactory factory;
    private static ValidatorFactory validators;
    private static final List<String> sql = new ArrayList<>();
    private final ObjectMapper mapper = new ObjectMapper();
    private EntityManager em;
    private ReviewService service;
    private UUID toiletId;
    private UUID userId;
    private static final LocalDateTime DATE = LocalDateTime.of(2026, 10, 28, 12, 0, 0, 123456000);

    @BeforeAll
    static void database() {
        String url = System.getenv("ENSER_TEST_DB_URL");
        assertTrue(url.matches("jdbc:postgresql://(localhost|127\\.0\\.0\\.1):[0-9]+/enser_cursor_test(\\?.*)?"),
                "Only a disposable local enser_cursor_test database is allowed");
        Configuration config = new Configuration();
        for (Class<?> entity : List.of(Review.class, User.class, Toilet.class, Role.class, Permission.class,
                ToiletImage.class, Achievement.class, UserAchievement.class, RefreshToken.class)) {
            config.addAnnotatedClass(entity);
        }
        config.setProperty("hibernate.connection.url", url);
        config.setProperty("hibernate.hbm2ddl.auto", "create-drop");
        config.setProperty("hibernate.default_schema", "cursor_" + UUID.randomUUID().toString().replace("-", ""));
        config.setProperty("hibernate.hbm2ddl.create_namespaces", "true");
        config.getProperties().put("hibernate.session_factory.statement_inspector", (StatementInspector) statement -> {
            sql.add(statement);
            return statement;
        });
        factory = config.buildSessionFactory();
        validators = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeDatabase() {
        if (factory != null) factory.close();
        if (validators != null) validators.close();
    }

    @BeforeEach
    void setup() {
        em = factory.createEntityManager();
        em.getTransaction().begin();
        User user = new User().setUsername(UUID.randomUUID().toString()).setEmail(UUID.randomUUID() + "@test.invalid")
                .setPassword("test-only").setCreatedAt(LocalDate.now());
        em.persist(user);
        Toilet toilet = new Toilet().setLatitude(BigDecimal.ONE).setLongitude(BigDecimal.ONE);
        em.persist(toilet);
        userId = user.getUuid();
        toiletId = toilet.getId();
        em.getTransaction().commit();
        service = new ReviewService(new JpaRepositoryFactory(em).getRepository(ReviewRepository.class),
                mock(ToiletService.class), mock(UserRepository.class), mock(ApplicationEventPublisher.class),
                new ReviewPatch(mapper, validators.getValidator()));
    }

    @AfterEach
    void closeEntityManager() {
        if (em.getTransaction().isActive()) em.getTransaction().rollback();
        em.close();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 10, 11, 25})
    void traversesEveryReviewOnceWithTiedDatesAndUnsignedUuidOrdering(int count) {
        List<UUID> expected = seed(count);
        // Another toilet must never leak into any page.
        Toilet other = new Toilet().setLatitude(BigDecimal.TEN).setLongitude(BigDecimal.TEN);
        em.getTransaction().begin();
        em.persist(other);
        em.getTransaction().commit();
        insert(UUID.randomUUID(), other.getId(), DATE.plusDays(1));
        sql.clear();
        List<UUID> actual = new ArrayList<>();
        String cursor = null;
        do {
            ReviewCursorPage page = service.getByToiletCursor(toiletId, cursor, 10);
            actual.addAll(page.content().stream().map(ReviewDto::id).toList());
            assertEquals(Math.min(10, count - (actual.size() - page.content().size())), page.content().size());
            assertEquals(actual.size() < count, page.hasMore());
            assertEquals(page.hasMore(), page.nextCursor() != null);
            cursor = page.nextCursor();
        } while (cursor != null);
        assertEquals(expected, actual);
        assertEquals(actual.size(), new HashSet<>(actual).size());
        assertTrue(sql.stream().noneMatch(s -> s.toLowerCase(Locale.ROOT).contains("offset")), sql.toString());
        assertTrue(sql.stream().noneMatch(s -> s.toLowerCase(Locale.ROOT).contains("count(")), sql.toString());
    }

    @Test
    void newReviewsDoNotShiftContinuationAndAppearOnRefresh() {
        List<UUID> expected = seed(25);
        ReviewCursorPage first = service.getByToiletCursor(toiletId, null, 10);
        UUID newest = UUID.randomUUID();
        insert(newest, toiletId, DATE.plusSeconds(1));
        // A new row with the boundary timestamp but a larger UUID also belongs before the cursor.
        insert(UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff"), toiletId, DATE);
        List<UUID> actual = new ArrayList<>(first.content().stream().map(ReviewDto::id).toList());
        String cursor = first.nextCursor();
        while (cursor != null) {
            ReviewCursorPage page = service.getByToiletCursor(toiletId, cursor, 10);
            actual.addAll(page.content().stream().map(ReviewDto::id).toList());
            cursor = page.nextCursor();
        }
        assertEquals(expected, actual);
        assertEquals(newest, service.getByToiletCursor(toiletId, null, 10).content().getFirst().id());
    }

    @Test
    void editingOrRemovingBoundaryDoesNotInvalidateCursor() {
        seed(11);
        ReviewCursorPage first = service.getByToiletCursor(toiletId, null, 10);
        ReviewDto last = first.content().getLast();
        var operations = mapper.readTree("""
                [{"op":"add","path":"/opinionText","value":"Edited"}]
                """);
        em.getTransaction().begin();
        service.patch(last.id(), operations, userId);
        em.getTransaction().commit();
        assertEquals(first.content().stream().map(ReviewDto::id).toList(),
                service.getByToiletCursor(toiletId, null, 10).content().stream().map(ReviewDto::id).toList());
        assertEquals("Edited", service.getByToiletCursor(toiletId, null, 10).content().getLast().opinionText());
        assertEquals(last.createdAt(), em.find(Review.class, last.id()).getCreatedAt());
        em.getTransaction().begin();
        em.remove(em.find(Review.class, last.id()));
        em.getTransaction().commit();
        assertEquals(1, service.getByToiletCursor(toiletId, first.nextCursor(), 10).content().size());
    }

    private List<UUID> seed(int count) {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            // Exercise UUIDs on both sides of Java's signed-long boundary; PostgreSQL uses unsigned ordering.
            UUID id = UUID.fromString((i % 2 == 0 ? "8" : "7") + UUID.randomUUID().toString().substring(1));
            insert(id, toiletId, DATE.minusDays(i / 21));
            ids.add(id);
        }
        ids.sort(Comparator.<UUID, LocalDateTime>comparing(id -> em.find(Review.class, id).getCreatedAt())
                .thenComparing(UUID::toString).reversed());
        return ids;
    }

    private void insert(UUID id, UUID toilet, LocalDateTime date) {
        em.getTransaction().begin();
        em.createNativeQuery("""
                INSERT INTO {h-schema}reviews (id, user_id, toilet_id, stars, smell_score, clean_score, created_at,
                has_paper, is_accessible, has_mirror, has_dryer, has_showers, has_diaper_table, has_benches)
                VALUES (:id, :user, :toilet, 3, 3, 3, :date, false, false, false, false, false, false, false)
                """).setParameter("id", id).setParameter("user", userId)
                .setParameter("toilet", toilet).setParameter("date", date).executeUpdate();
        em.getTransaction().commit();
    }
}
