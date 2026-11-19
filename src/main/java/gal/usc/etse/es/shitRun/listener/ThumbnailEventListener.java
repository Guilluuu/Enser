package gal.usc.etse.es.shitRun.listener;

import gal.usc.etse.es.shitRun.event.ToiletImageUploadedEvent;
import gal.usc.etse.es.shitRun.service.ThumbnailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class ThumbnailEventListener {
    private final ThumbnailService thumbnails;

    @Async("thumbnailExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onToiletImageUploaded(ToiletImageUploadedEvent event) {
        try {
            thumbnails.generate(event.imageId());
        } catch (IOException | RuntimeException failure) {
            log.warn("Cannot generate thumbnail for {}", event.imageId(), failure);
        }
    }
}
