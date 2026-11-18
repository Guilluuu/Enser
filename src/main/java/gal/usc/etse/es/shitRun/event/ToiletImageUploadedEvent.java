package gal.usc.etse.es.shitRun.event;

import java.util.UUID;

public record ToiletImageUploadedEvent(UUID imageId, UUID userId) {
}
