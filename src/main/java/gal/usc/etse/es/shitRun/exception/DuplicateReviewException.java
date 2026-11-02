package gal.usc.etse.es.shitRun.exception;

import lombok.Getter;

import java.util.UUID;

@Getter
public class DuplicateReviewException extends RuntimeException {
    private final UUID userId;
    private final UUID toiletId;

    public DuplicateReviewException(UUID userId, UUID toiletId) {
        super("User " + userId + " has already reviewed toilet " + toiletId);
        this.userId = userId;
        this.toiletId = toiletId;
    }
}
