package gal.usc.etse.es.shitRun.controller;

import gal.usc.etse.es.shitRun.model.entity.Review;
import gal.usc.etse.es.shitRun.model.entity.Toilet;
import gal.usc.etse.es.shitRun.repository.ReviewRepository;
import gal.usc.etse.es.shitRun.repository.UserRepository;
import gal.usc.etse.es.shitRun.service.*;
import org.junit.jupiter.api.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

class ToiletReviewCursorControllerTest {
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private ReviewRepository reviews;
    private final UUID toiletId = UUID.randomUUID();

    @BeforeEach
    void setup() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Config.class);
        context.refresh();
        mvc = webAppContextSetup(context).apply(springSecurity()).build();
        reviews = context.getBean(ReviewRepository.class);
    }

    @AfterEach
    void close() { context.close(); }

    @Test
    void defaultsToTenAndSerializesTerminalCursorAsNull() throws Exception {
        when(reviews.findLatestByToiletId(eq(toiletId), any())).thenReturn(List.of());
        mvc.perform(get("/toilets/{id}/reviews/cursor", toiletId).with(user("reader").authorities(new SimpleGrantedAuthority("review:read"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.hasMore").value(false))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"nextCursor\":null")));
        verify(reviews).findLatestByToiletId(toiletId, Limit.of(11));
    }

    @Test
    void returnsAndAcceptsCursorAndRejectsItForAnotherToilet() throws Exception {
        Review review = new Review().setId(UUID.randomUUID()).setToilet(new Toilet().setId(toiletId))
                .setCreatedAt(LocalDateTime.of(2026, 10, 28, 12, 0));
        when(reviews.findLatestByToiletId(eq(toiletId), any())).thenReturn(List.of(review, review));
        String response = mvc.perform(get("/toilets/{id}/reviews/cursor", toiletId).param("size", "1")
                        .with(user("reader").authorities(new SimpleGrantedAuthority("review:read"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.content[0].id").value(review.getId().toString()))
                .andReturn().getResponse().getContentAsString();
        String cursor = new tools.jackson.databind.ObjectMapper().readTree(response).get("nextCursor").asString();
        when(reviews.findAfterByToiletId(eq(toiletId), any(), any(), any())).thenReturn(List.of());
        mvc.perform(get("/toilets/{id}/reviews/cursor", toiletId).param("cursor", cursor)
                        .with(user("reader").authorities(new SimpleGrantedAuthority("review:read"))))
                .andExpect(status().isOk());
        verify(reviews).findAfterByToiletId(toiletId, review.getCreatedAt(), review.getId(), Limit.of(11));
        mvc.perform(get("/toilets/{id}/reviews/cursor", UUID.randomUUID()).param("cursor", cursor)
                        .with(user("reader").authorities(new SimpleGrantedAuthority("review:read"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidParametersReturnBadRequest() throws Exception {
        for (String size : List.of("0", "-1", "101", "abc", "1.5", "2147483648")) {
            mvc.perform(get("/toilets/{id}/reviews/cursor", toiletId).param("size", size)
                            .with(user("reader").authorities(new SimpleGrantedAuthority("review:read"))))
                    .andExpect(status().isBadRequest());
        }
        for (String cursor : List.of("", " ", "bad-cursor", "a".repeat(257))) {
            mvc.perform(get("/toilets/{id}/reviews/cursor", toiletId).param("cursor", cursor)
                            .with(user("reader").authorities(new SimpleGrantedAuthority("review:read"))))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/toilets/not-a-uuid/reviews/cursor")
                        .with(user("reader").authorities(new SimpleGrantedAuthority("review:read"))))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(reviews);
    }

    @Test
    void cursorReadsArePublicEvenWithoutReadPermission() throws Exception {
        when(reviews.findLatestByToiletId(eq(toiletId), any())).thenReturn(List.of());
        mvc.perform(get("/toilets/{id}/reviews/cursor", toiletId)).andExpect(status().isOk());
        mvc.perform(get("/toilets/{id}/reviews/cursor", toiletId)
                        .with(user("writer").authorities(new SimpleGrantedAuthority("review:create"))))
                .andExpect(status().isOk());
        verify(reviews, times(2)).findLatestByToiletId(toiletId, Limit.of(11));
    }

    @Test
    void legacyEndpointStillReturnsNumberedPage() throws Exception {
        when(reviews.findByToiletId(eq(toiletId), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(2, 5), 0));
        mvc.perform(get("/toilets/{id}/reviews", toiletId).param("page", "2").param("size", "5")
                        .with(user("reader").authorities(new SimpleGrantedAuthority("review:read"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.number").value(2)).andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(0));
        verify(reviews, never()).findLatestByToiletId(any(), any());
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @EnableMethodSecurity
    static class Config {
        @Bean ReviewRepository reviews() { return mock(ReviewRepository.class); }
        @Bean ReviewService service(ReviewRepository reviews) {
            return new ReviewService(reviews, mock(ToiletService.class), mock(UserRepository.class), mock(ApplicationEventPublisher.class), mock(ReviewPatch.class));
        }
        @Bean ToiletController controller(ReviewService service) {
            return new ToiletController(mock(ToiletService.class), service, mock(ToiletImageService.class), mock(UserService.class));
        }
        @Bean ErrorController errors() { return new ErrorController(); }
        @Bean SecurityFilterChain security(HttpSecurity http) {
            return http.csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers(org.springframework.http.HttpMethod.GET, "/toilets/**").permitAll()
                            .anyRequest().authenticated()).build();
        }
    }
}
