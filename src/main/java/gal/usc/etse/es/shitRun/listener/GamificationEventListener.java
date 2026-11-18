package gal.usc.etse.es.shitRun.listener;

import gal.usc.etse.es.shitRun.event.ReviewCreatedEvent;
import gal.usc.etse.es.shitRun.event.ToiletImageUploadedEvent;
import gal.usc.etse.es.shitRun.service.GamificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class GamificationEventListener {
    private final GamificationService gamificationService;

    @EventListener
    public void onReviewCreated(ReviewCreatedEvent event) {
        gamificationService.awardPoints(event.userId(), "REVIEW");
        gamificationService.checkAchievements(event.userId());
    }

    @EventListener
    public void onToiletImageUploaded(ToiletImageUploadedEvent event) {
        gamificationService.awardPoints(event.userId(), "IMAGE");
        gamificationService.checkAchievements(event.userId());
    }
}
