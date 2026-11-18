package gal.usc.etse.es.shitRun.controller;

import gal.usc.etse.es.shitRun.listener.GamificationEventListener;
import gal.usc.etse.es.shitRun.model.dto.ReviewDto;
import gal.usc.etse.es.shitRun.model.entity.Review;
import gal.usc.etse.es.shitRun.model.entity.Toilet;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.repository.ReviewRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import gal.usc.etse.es.shitRun.service.GamificationService;
import gal.usc.etse.es.shitRun.service.ReviewPatch;
import gal.usc.etse.es.shitRun.service.ReviewService;
import gal.usc.etse.es.shitRun.service.ToiletService;
import gal.usc.etse.es.shitRun.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

// Exercise the real controller, patch engine, validation, ownership and update logic with mocked collaborators.
class ReviewPatchControllerTest {
    private static final String PATCH_TYPE = "application/json-patch+json";
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private ReviewRepository reviews;
    private ToiletService toilets;
    private GamificationService gamification;
    private Review review;
    private ReviewDto original;
    private final UUID reviewId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID toiletId = UUID.randomUUID();

    @BeforeEach
    void setup() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Config.class);
        context.refresh();
        mvc = webAppContextSetup(context).apply(springSecurity()).build();
        reviews = context.getBean(ReviewRepository.class);
        toilets = context.getBean(ToiletService.class);
        gamification = context.getBean(GamificationService.class);
        review = new Review().setId(reviewId)
                .setUser(new User().setUuid(userId).setUsername("owner"))
                .setToilet(new Toilet().setId(toiletId))
                .setCreatedAt(LocalDateTime.of(2025, 1, 2, 12, 0))
                .setStars(1).setSmellScore(2).setCleanScore(3)
                .setOpinionText("Original").setHasPaper(true);
        original = ReviewDto.from(review);
        when(reviews.findByIdForUpdate(reviewId)).thenReturn(Optional.of(review));
        when(reviews.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        UserService users = context.getBean(UserService.class);
        when(users.loadUserByUsername("owner")).thenReturn(review.getUser());
        when(users.loadUserByUsername("other")).thenReturn(new User().setUuid(UUID.randomUUID()));
    }

    @AfterEach
    void close() { context.close(); }

    @ParameterizedTest
    @ValueSource(strings = {"/api/reviews/{id}", "/reviews/{id}"})
    void partiallyUpdatesBothDirectAndProxyRoutes(String route) throws Exception {
        User author = review.getUser();
        Toilet toilet = review.getToilet();
        mvc.perform(patch(route, reviewId).with(user("owner").authorities(new SimpleGrantedAuthority("review:update")))
                        .contentType(PATCH_TYPE).content("""
                                [{"op":"replace","path":"/stars","value":5}]
                                """))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.stars").value(5))
                .andExpect(jsonPath("$.opinionText").value("Original"))
                .andExpect(jsonPath("$.smellScore").value(2))
                .andExpect(jsonPath("$.hasPaper").value(true))
                .andExpect(jsonPath("$.id").value(reviewId.toString()))
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.toiletId").value(toiletId.toString()));
        assertEquals(original.createdAt(), review.getCreatedAt());
        assertSame(author, review.getUser());
        assertSame(toilet, review.getToilet());
        var order = inOrder(reviews, toilets);
        order.verify(reviews).save(review);
        order.verify(toilets).recalculateStats(toiletId);
        verifyNoInteractions(gamification);
    }

    @ParameterizedTest
    @ValueSource(strings = {"hasPaper", "isAccessible", "hasMirror", "hasDryer", "hasShowers", "hasDiaperTable", "hasBenches"})
    void updatesEveryEditableFlag(String field) throws Exception {
        boolean value = !field.equals("hasPaper");
        patchAsOwner("[{\"op\":\"replace\",\"path\":\"/" + field + "\",\"value\":" + value + "}]")
                .andExpect(status().isOk()).andExpect(jsonPath("$." + field).value(value));
        verify(reviews).save(review);
        verify(toilets).recalculateStats(toiletId);
        verifyNoInteractions(gamification);
    }

    @Test
    void appliesAllSixOperationsInOrderAndValidatesOnlyTheFinalDocument() throws Exception {
        patchAsOwner("""
                [{"op":"test","path":"/stars","value":1.0},
                 {"op":"replace","path":"/stars","value":0},
                 {"op":"replace","path":"/stars","value":4},
                 {"op":"copy","from":"/stars","path":"/cleanScore"},
                 {"op":"move","from":"/smellScore","path":"/stars"},
                 {"op":"add","path":"/smellScore","value":5},
                 {"op":"remove","path":"/opinionText"},
                 {"op":"add","path":"/opinionText","value":"Actualizada","ignored":true},
                 {"op":"replace","path":"/hasPaper","value":false}]
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stars").value(2))
                .andExpect(jsonPath("$.cleanScore").value(4))
                .andExpect(jsonPath("$.smellScore").value(5))
                .andExpect(jsonPath("$.opinionText").value("Actualizada"))
                .andExpect(jsonPath("$.hasPaper").value(false));
        verify(reviews).save(review);
        verify(toilets).recalculateStats(toiletId);
        verifyNoInteractions(gamification);
    }

    @Test
    void allowsRemovingOptionalOpinionAndIgnoresUnrelatedOperationMembers() throws Exception {
        patchAsOwner("""
                [{"op":"remove","path":"/opinionText","from":"/userId"}]
                """).andExpect(status().isOk());
        assertNull(review.getOpinionText());
        assertEquals(original.stars(), review.getStars());
    }

    @Test
    void acceptsAnEmptyPatch() throws Exception {
        patchAsOwner("[]").andExpect(status().isOk());
        assertEquals(original, ReviewDto.from(review));
        verifyNoInteractions(gamification);
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "userId", "username", "toiletId", "createdAt", "user", "toilet",
            "unknown", "stars/value", "st~1ars", "st~0ars", "stars/", ""})
    void rejectsProtectedUnknownAndNestedPaths(String field) throws Exception {
        patchAsOwner("[{\"op\":\"replace\",\"path\":\"/" + field + "\",\"value\":5}]")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid review patch"))
                .andExpect(jsonPath("$.type").value("http://localhost/error/invalid-review-patch"));
        assertNoChanges();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}", "null", "[null]", "[1]", "[{}]",
            "[{\"op\":\"unknown\",\"path\":\"/stars\",\"value\":5}]",
            "[{\"op\":\"REPLACE\",\"path\":\"/stars\",\"value\":5}]",
            "[{\"path\":\"/stars\",\"value\":5}]",
            "[{\"op\":null,\"path\":\"/stars\",\"value\":5}]",
            "[{\"op\":\"replace\",\"path\":1,\"value\":5}]",
            "[{\"op\":\"replace\",\"path\":\"\",\"value\":{}}]",
            "[{\"op\":\"replace\",\"path\":\"/stars\"}]",
            "[{\"op\":\"copy\",\"path\":\"/stars\"}]",
            "[{\"op\":\"copy\",\"from\":\"/userId\",\"path\":\"/opinionText\"}]",
            "[{\"op\":\"move\",\"from\":\"/id\",\"path\":\"/opinionText\"}]",
            "[{\"op\":\"replace\",\"path\":\"/stars\",\"value\":5},{\"op\":\"test\",\"path\":\"/stars\",\"value\":1}]",
            "[{\"op\":\"remove\",\"path\":\"/opinionText\"},{\"op\":\"replace\",\"path\":\"/opinionText\",\"value\":\"x\"}]",
            "[{\"op\":\"remove\",\"path\":\"/opinionText\"},{\"op\":\"remove\",\"path\":\"/opinionText\"}]"
    })
    void invalidOperationsFailAtomicallyWithCentralizedErrors(String body) throws Exception {
        patchAsOwner(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid review patch"));
        assertNoChanges();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"op\":\"replace\",\"path\":\"/stars\",\"value\":0}",
            "{\"op\":\"replace\",\"path\":\"/stars\",\"value\":6}",
            "{\"op\":\"replace\",\"path\":\"/smellScore\",\"value\":0}",
            "{\"op\":\"replace\",\"path\":\"/cleanScore\",\"value\":6}",
            "{\"op\":\"replace\",\"path\":\"/stars\",\"value\":null}",
            "{\"op\":\"replace\",\"path\":\"/stars\",\"value\":\"5\"}",
            "{\"op\":\"replace\",\"path\":\"/stars\",\"value\":1.5}",
            "{\"op\":\"replace\",\"path\":\"/stars\",\"value\":9999999999999}",
            "{\"op\":\"replace\",\"path\":\"/hasPaper\",\"value\":null}",
            "{\"op\":\"replace\",\"path\":\"/hasPaper\",\"value\":\"false\"}",
            "{\"op\":\"replace\",\"path\":\"/opinionText\",\"value\":{}}",
            "{\"op\":\"remove\",\"path\":\"/stars\"}",
            "{\"op\":\"remove\",\"path\":\"/hasPaper\"}"
    })
    void validatesResultWithoutCoercingInvalidTypesOrChangingTheEntity(String operation) throws Exception {
        patchAsOwner("[" + operation + "]").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid review patch"));
        assertNoChanges();
    }

    @Test
    void anotherAuthorCannotPatchEvenWithUpdatePermission() throws Exception {
        mvc.perform(patch("/api/reviews/{id}", reviewId).with(user("other")
                        .authorities(new SimpleGrantedAuthority("review:update")))
                        .contentType(PATCH_TYPE).content("[]"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Access denied"));
        assertNoChanges();
    }

    @Test
    void requiresAuthenticationAndUpdatePermission() throws Exception {
        mvc.perform(patch("/api/reviews/{id}", reviewId).contentType(PATCH_TYPE).content("[]"))
                .andExpect(status().is4xxClientError());
        mvc.perform(patch("/api/reviews/{id}", reviewId).with(user("owner")
                        .authorities(new SimpleGrantedAuthority("review:create")))
                        .contentType(PATCH_TYPE).content("[]"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(reviews);
        assertNoChanges();
    }

    @Test
    void missingReviewUsesExistingNotFoundHandler() throws Exception {
        mvc.perform(patch("/api/reviews/{id}", UUID.randomUUID()).with(user("owner")
                        .authorities(new SimpleGrantedAuthority("review:update")))
                        .contentType(PATCH_TYPE).content("[]"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Review not found"));
        assertNoChanges();
    }

    @Test
    void rejectsMalformedJsonAndWrongContentType() throws Exception {
        patchAsOwner("[{broken]").andExpect(status().isBadRequest());
        mvc.perform(patch("/api/reviews/{id}", reviewId).with(user("owner")
                        .authorities(new SimpleGrantedAuthority("review:update")))
                        .contentType("application/json").content("[]"))
                .andExpect(status().isUnsupportedMediaType());
        assertNoChanges();
    }

    private org.springframework.test.web.servlet.ResultActions patchAsOwner(String body) throws Exception {
        return mvc.perform(patch("/api/reviews/{id}", reviewId).with(user("owner")
                        .authorities(new SimpleGrantedAuthority("review:update")))
                .contentType(PATCH_TYPE).content(body));
    }

    private void assertNoChanges() {
        assertEquals(original, ReviewDto.from(review));
        verify(reviews, never()).save(any());
        verifyNoInteractions(toilets, gamification);
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @EnableMethodSecurity
    static class Config {
        @Bean ReviewRepository reviews() { return mock(ReviewRepository.class); }
        @Bean UserRepository userRepository() { return mock(UserRepository.class); }
        @Bean ToiletService toilets() { return mock(ToiletService.class); }
        @Bean GamificationService gamification() { return mock(GamificationService.class); }
        @Bean GamificationEventListener listener(GamificationService gamification) {
            return new GamificationEventListener(gamification);
        }
        @Bean UserService users() { return mock(UserService.class); }
        @Bean ObjectMapper mapper() { return new ObjectMapper(); }
        @Bean static DefaultConversionService conversionService() { return new DefaultConversionService(); }
        @Bean LocalValidatorFactoryBean patchValidator() { return new LocalValidatorFactoryBean(); }
        @Bean ReviewPatch reviewPatch(ObjectMapper mapper) { return new ReviewPatch(mapper, patchValidator()); }
        @Bean ReviewService service(ReviewRepository reviews, ToiletService toilets, UserRepository users,
                                    ApplicationEventPublisher events, ReviewPatch patch) {
            return new ReviewService(reviews, toilets, users, events, patch);
        }
        @Bean ReviewController controller(ReviewService reviews, UserService users) { return new ReviewController(reviews, users); }
        @Bean ErrorController errors() { return new ErrorController(); }
        @Bean SecurityFilterChain security(HttpSecurity http) {
            return http.csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth -> auth.anyRequest().authenticated()).build();
        }
    }
}
