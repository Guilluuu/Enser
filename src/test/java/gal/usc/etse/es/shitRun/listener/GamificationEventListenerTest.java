package gal.usc.etse.es.shitRun.listener;

import gal.usc.etse.es.shitRun.event.ReviewCreatedEvent;
import gal.usc.etse.es.shitRun.event.ToiletImageUploadedEvent;
import gal.usc.etse.es.shitRun.service.GamificationService;
import gal.usc.etse.es.shitRun.service.GamificationService.Contribution;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.UUID;

import static org.mockito.Mockito.*;

class GamificationEventListenerTest {
    private final GamificationService gamification = mock(GamificationService.class);
    private final UUID userId = UUID.randomUUID();

    @Test
    void rewardsReviewAndChecksAchievements() {
        publishAndVerify(new ReviewCreatedEvent(UUID.randomUUID(), userId), Contribution.REVIEW);
    }

    @Test
    void rewardsImageAndChecksAchievements() {
        publishAndVerify(new ToiletImageUploadedEvent(UUID.randomUUID(), userId), Contribution.IMAGE);
    }

    private void publishAndVerify(Object event, Contribution contribution) {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(GamificationEventListener.class, () -> new GamificationEventListener(gamification));
            context.refresh();

            context.publishEvent(event);

            verify(gamification).rewardContribution(userId, contribution);
            verifyNoMoreInteractions(gamification);
        }
    }
}
