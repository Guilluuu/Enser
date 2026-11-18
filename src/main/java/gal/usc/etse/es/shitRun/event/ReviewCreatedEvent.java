package gal.usc.etse.es.shitRun.event;

import java.util.UUID;

public record ReviewCreatedEvent(UUID reviewId, UUID userId) {
}
