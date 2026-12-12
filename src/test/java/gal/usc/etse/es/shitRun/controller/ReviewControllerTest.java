package gal.usc.etse.es.shitRun.controller;

import gal.usc.etse.es.shitRun.exception.DuplicateReviewException;
import gal.usc.etse.es.shitRun.model.entity.User;
import gal.usc.etse.es.shitRun.service.ReviewService;
import gal.usc.etse.es.shitRun.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

class ReviewControllerTest {
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private ReviewService reviews;
    private final UUID reviewId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private static final String BODY = """
            {"stars":5,"opinionText":"Bien","hasPaper":true,"isAccessible":true,
             "smellScore":3,"cleanScore":4,"hasMirror":true,"hasDryer":true,
             "hasShowers":true,"hasDiaperTable":true,"hasBenches":true}
            """;

    @BeforeEach
    void setup() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Config.class);
        context.refresh();
        mvc = webAppContextSetup(context).apply(springSecurity()).build();
        reviews = context.getBean(ReviewService.class);
        when(context.getBean(UserService.class).loadUserByUsername("owner"))
                .thenReturn(new User().setUuid(userId));
    }

    @AfterEach
    void close() { context.close(); }

    @Test
    void putIsNoLongerSupportedForReviewEdits() throws Exception {
        mvc.perform(put("/reviews/{id}", reviewId).with(user("owner")
                        .authorities(new SimpleGrantedAuthority("review:update")))
                        .contentType("application/json").content(BODY))
                .andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(reviews);
    }

    @Test
    void duplicateReturnsFriendlyConflictAndStableType() throws Exception {
        UUID toiletId = UUID.randomUUID();
        when(reviews.create(any(), any(), any())).thenThrow(new DuplicateReviewException(userId, toiletId));
        mvc.perform(post("/toilets/{id}/reviews", toiletId).with(user("owner")
                        .authorities(new SimpleGrantedAuthority("review:create")))
                        .contentType("application/json").content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Review already exists"))
                .andExpect(jsonPath("$.detail").value("Ya has publicado una reseña para este baño. Puedes editar la reseña existente."))
                .andExpect(jsonPath("$.type").value("http://localhost/error/duplicate-review"));
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @EnableMethodSecurity
    static class Config {
        @Bean ReviewService reviews() { return mock(ReviewService.class); }
        @Bean UserService users() { return mock(UserService.class); }
        @Bean ReviewController controller(ReviewService reviews, UserService users) { return new ReviewController(reviews, users); }
        @Bean ErrorController errors() { return new ErrorController(); }
        @Bean SecurityFilterChain security(HttpSecurity http) {
            return http.csrf(csrf -> csrf.disable())
                    .authorizeHttpRequests(auth -> auth.anyRequest().authenticated()).build();
        }
    }
}
