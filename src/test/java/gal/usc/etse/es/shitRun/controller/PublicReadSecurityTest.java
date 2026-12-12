package gal.usc.etse.es.shitRun.controller;

import gal.usc.etse.es.shitRun.configuration.APIConfiguration;
import gal.usc.etse.es.shitRun.configuration.SecurityConfiguration;
import gal.usc.etse.es.shitRun.configuration.WebMvcConfig;
import gal.usc.etse.es.shitRun.filter.JWTFilter;
import gal.usc.etse.es.shitRun.model.dto.*;
import gal.usc.etse.es.shitRun.model.entity.Review;
import gal.usc.etse.es.shitRun.model.entity.Toilet;
import gal.usc.etse.es.shitRun.ratelimit.RateLimitingInterceptor;
import gal.usc.etse.es.shitRun.ratelimit.RateLimitingService;
import gal.usc.etse.es.shitRun.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.context.annotation.*;
import org.springframework.core.io.FileSystemResource;
import org.springframework.data.domain.Page;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

// Exercise both the production HTTP filter chain and the controllers' method security.
class PublicReadSecurityTest {
    private static final UUID ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String FORM = """
            {"stars":4,"smellScore":3,"cleanScore":5,"hasPaper":true,"isAccessible":false,
             "hasMirror":false,"hasDryer":false,"hasShowers":false,"hasDiaperTable":false,"hasBenches":false}
            """;
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    @TempDir Path directory;

    @BeforeEach void setup() throws Exception {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Config.class);
        context.refresh();
        mvc = webAppContextSetup(context).apply(springSecurity()).build();
        var toilets = context.getBean(ToiletService.class);
        var reviews = context.getBean(ReviewService.class);
        var images = context.getBean(ToiletImageService.class);
        var toilet = ToiletDto.from(new Toilet().setId(ID).setCity("Santiago"));
        when(toilets.getAll(any(), any(), any())).thenReturn(Page.empty());
        when(toilets.getById(ID)).thenReturn(toilet);
        when(toilets.getInBoundingBox(any(), any(), any(), any())).thenReturn(List.of(toilet));
        when(toilets.getToiletOfTheMonth("Santiago")).thenReturn(Optional.of(toilet));
        when(reviews.getByToiletCursor(ID, null, 10)).thenReturn(new ReviewCursorPage(List.of(), null, false));
        when(reviews.getById(ID)).thenReturn(ReviewDto.from(new Review().setId(ID)));
        when(images.getByToilet(ID)).thenReturn(List.of());
        Path image = Files.write(directory.resolve("photo.png"), new byte[]{1, 2, 3});
        when(images.loadImageAsResource("photo.png")).thenReturn(new FileSystemResource(image));
    }

    @AfterEach void close() { context.close(); }

    @ParameterizedTest
    @ValueSource(strings = {"/toilets", "/toilets/map?minLat=42&maxLat=43&minLng=-9&maxLng=-8",
            "/toilets/{id}", "/toilets/month?city=Santiago", "/toilets/{id}/reviews",
            "/toilets/{id}/images", "/reviews/{id}", "/images/photo.png",
            "/achievements"})
    void readsWorkWithoutAuthenticationOrReadAuthorities(String route) throws Exception {
        mvc.perform(get(route, ID)).andExpect(status().isOk());
        mvc.perform(get(route, ID).with(user("no-permissions").authorities(List.of())))
                .andExpect(status().isOk());
    }

    @Test void monthlyCityRemainsRequiredAndIsPassedToTheService() throws Exception {
        mvc.perform(get("/toilets/month")).andExpect(status().isBadRequest());
        mvc.perform(get("/toilets/month").param("city", "Santiago"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.city").value("Santiago"));
        mvc.perform(get("/toilets/month").param("city", "Unknown"))
                .andExpect(status().isNotFound());
        verify(context.getBean(ToiletService.class)).getToiletOfTheMonth("Santiago");
    }

    @Test void nearestToiletReturnsTheToiletAndDistanceWithoutAuthentication() throws Exception {
        var toilets = context.getBean(ToiletService.class);
        var toilet = ToiletDto.from(new Toilet().setId(ID).setCity("Santiago"));
        when(toilets.getNearest(new BigDecimal("42.88"), new BigDecimal("-8.54")))
                .thenReturn(Optional.of(new NearestToiletDto(toilet, 350.5)));

        mvc.perform(get("/toilets/nearest").param("latitude", "42.88").param("longitude", "-8.54"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toilet.id").value(ID.toString()))
                .andExpect(jsonPath("$.distanceMeters").value(350.5));
        mvc.perform(get("/toilets/nearest").param("latitude", "-90").param("longitude", "180"))
                .andExpect(status().isNoContent());
    }

    @ParameterizedTest
    @ValueSource(strings = {"latitude=91&longitude=0", "latitude=0&longitude=-181",
            "latitude=NaN&longitude=0", "longitude=0"})
    void nearestToiletRejectsInvalidOrMissingCoordinates(String query) throws Exception {
        mvc.perform(get("/toilets/nearest?" + query)).andExpect(status().isBadRequest());
        verify(context.getBean(ToiletService.class), never()).getNearest(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/users/me", "/users/{id}", "/users/{id}/reviews", "/users/{id}/achievements"})
    void userReadsRemainPrivate(String route) throws Exception {
        mvc.perform(get(route, ID)).andExpect(status().isUnauthorized());
    }

    @Test
    void emailIsVisibleOnlyInTheAuthenticatedUsersOwnProfile() throws Exception {
        var users = context.getBean(UserService.class);
        var ownProfile = new User(ID, "member", "unused-test-password", "member@example.test", 0, 0, null, Set.of("USER"));
        var otherProfile = new User(UUID.randomUUID(), "other", null, "other@example.test", 0, 0, null, Set.of("USER"));
        when(users.getByUsername("member")).thenReturn(ownProfile);
        when(users.findById(otherProfile.uuid())).thenReturn(Optional.of(otherProfile));
        when(users.list(null)).thenReturn(List.of(otherProfile));
        when(users.list("other")).thenReturn(List.of(otherProfile));
        var member = user("member").roles("USER");

        mvc.perform(get("/users/me").with(member)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("member@example.test"))
                .andExpect(jsonPath("$.roles[0]").value("USER"))
                .andExpect(jsonPath("$.password").doesNotHaveJsonPath());
        mvc.perform(get("/users/{id}", otherProfile.uuid()).with(member)).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("other"))
                .andExpect(jsonPath("$.email").doesNotHaveJsonPath());
        mvc.perform(get("/users/{id}", UUID.randomUUID()).with(member)).andExpect(status().isNotFound());
        mvc.perform(get("/users/other").with(member)).andExpect(status().isBadRequest());
        mvc.perform(get("/users").header("API-Version", "0").with(member)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].username").value("other"))
                .andExpect(jsonPath("$[0].email").doesNotHaveJsonPath());
        mvc.perform(get("/users").param("username", "other").header("API-Version", "0").with(member))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].uuid").value(otherProfile.uuid().toString()))
                .andExpect(jsonPath("$[0].email").doesNotHaveJsonPath());
        mvc.perform(get("/users").param("sort", "email").with(member)).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"latitude\":42,\"longitude\":-8,\"city\":\"Santiago\"}",
            "{\"latitude\":42,\"longitude\":-8,\"city\":\"Santiago\",\"hasGoldenCrown\":true,\"tier\":\"DIAMOND\"}"
    })
    void creatingAToiletAcceptsOnlyTheLocationAsInput(String body) throws Exception {
        var users = context.getBean(UserService.class);
        var toilets = context.getBean(ToiletService.class);
        var location = new CreateToiletRequest(BigDecimal.valueOf(42), BigDecimal.valueOf(-8), "Santiago");
        var created = ToiletDto.from(new Toilet().setId(ID).setLatitude(location.latitude())
                .setLongitude(location.longitude()).setCity(location.city()).setTier("BRONZE"));
        when(users.loadUserByUsername("creator")).thenReturn(new gal.usc.etse.es.shitRun.model.entity.User().setUuid(ID));
        when(toilets.create(location, ID)).thenReturn(created);

        mvc.perform(post("/toilets").with(user("creator").authorities(new SimpleGrantedAuthority("toilet:create")))
                        .contentType("application/json").content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tier").value("BRONZE"))
                .andExpect(jsonPath("$.hasGoldenCrown").value(false));
        verify(toilets).create(location, ID);
    }

    @Test void writesRemainProtectedByAuthenticationAndPermissions() throws Exception {
        var requests = List.of(
                post("/toilets").contentType("application/json").content("{\"latitude\":42,\"longitude\":-8,\"city\":\"Santiago\",\"hasGoldenCrown\":false}"),
                post("/toilets/{id}/reviews", ID).contentType("application/json").content(FORM),
                patch("/reviews/{id}", ID).contentType("application/json-patch+json").content("[]"),
                multipart("/toilets/{id}/images", ID).file(new MockMultipartFile("file", "photo.png", "image/png", new byte[]{1})));
        for (var request : requests) {
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.with(user("reader").roles("USER"))).andExpect(status().isForbidden());
        }
        mvc.perform(post("/images/photo.png")).andExpect(status().isUnauthorized());
    }

    @Test void writeQuotasFollowTheAuthenticatedUserAcrossToilets() throws Exception {
        var alice = user("alice").authorities(new SimpleGrantedAuthority("review:create"),
                new SimpleGrantedAuthority("toilet_image:create"));
        var bob = user("bob").authorities(new SimpleGrantedAuthority("review:create"));
        var users = context.getBean(UserService.class);
        when(users.loadUserByUsername(anyString()))
                .thenReturn(new gal.usc.etse.es.shitRun.model.entity.User().setUuid(ID));
        when(context.getBean(ReviewService.class).create(any(), any(), any()))
                .thenReturn(ReviewDto.from(new Review().setId(ID)));

        for (int remaining = 9; remaining >= 0; remaining--) {
            mvc.perform(post("/toilets/{id}/reviews", ID).with(alice).contentType("application/json").content(FORM))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("X-Rate-Limit-Remaining", Integer.toString(remaining)));
        }
        var otherToilet = UUID.randomUUID();
        mvc.perform(post("/toilets/{id}/reviews", otherToilet).with(alice).contentType("application/json").content(FORM))
                .andExpect(status().isTooManyRequests());
        mvc.perform(post("/toilets/{id}/reviews", otherToilet).with(bob).contentType("application/json").content(FORM))
                .andExpect(status().isCreated()).andExpect(header().string("X-Rate-Limit-Remaining", "9"));

        var image = new MockMultipartFile("file", "photo.png", "image/png", new byte[]{1});
        for (int remaining = 4; remaining >= 0; remaining--) {
            mvc.perform(multipart("/toilets/{id}/images", ID).file(image).with(alice))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("X-Rate-Limit-Remaining", Integer.toString(remaining)));
        }
        mvc.perform(multipart("/toilets/{id}/images", otherToilet).file(image).with(alice))
                .andExpect(status().isTooManyRequests());
        mvc.perform(get("/toilets/{id}/images", ID)).andExpect(status().isOk())
                .andExpect(header().doesNotExist("X-Rate-Limit-Remaining"));
    }

    @Configuration @EnableWebMvc @EnableWebSecurity
    @Import({SecurityConfiguration.class, WebMvcConfig.class, RateLimitingInterceptor.class, RateLimitingService.class,
            APIConfiguration.class, ToiletController.class, ReviewController.class, UserController.class,
            ToiletImageController.class, AchievementController.class, ErrorController.class})
    static class Config {
        @Bean static ApplicationConversionService conversionService() { return new ApplicationConversionService(); }
        @Bean AuthenticationService authentication() {
            var service = mock(AuthenticationService.class);
            when(service.loadRoleHierarchy()).thenReturn(RoleHierarchyImpl.fromHierarchy("ROLE_ADMIN > ROLE_USER"));
            return service;
        }
        @Bean ToiletService toilets() { return mock(ToiletService.class); }
        @Bean ReviewService reviews() { return mock(ReviewService.class); }
        @Bean ToiletImageService images() { return mock(ToiletImageService.class); }
        @Bean UserService users() { return mock(UserService.class); }
        @Bean AchievementService achievements() { return mock(AchievementService.class); }
        @Bean JWTFilter filter(AuthenticationService service, @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
            return new JWTFilter(service, errors);
        }
    }
}
