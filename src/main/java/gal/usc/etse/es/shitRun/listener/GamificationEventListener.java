package gal.usc.etse.es.shitRun.listener;

import gal.usc.etse.es.shitRun.event.ReviewCreatedEvent;
import gal.usc.etse.es.shitRun.event.ToiletImageUploadedEvent;
import gal.usc.etse.es.shitRun.service.GamificationService;
import gal.usc.etse.es.shitRun.service.GamificationService.Contribution;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class GamificationEventListener {
    private final GamificationService gamificationService;

    @EventListener
    public void onReviewCreated(ReviewCreatedEvent event) {
        gamificationService.rewardContribution(event.userId(), Contribution.REVIEW);
    }

    @EventListener
    public void onToiletImageUploaded(ToiletImageUploadedEvent event) {
        gamificationService.rewardContribution(event.userId(), Contribution.IMAGE);
    }
}
