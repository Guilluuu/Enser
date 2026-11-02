package gal.usc.etse.es.shitRun.exception;

import lombok.Getter;

import java.util.UUID;

@Getter
public class ReviewNotFoundException extends RuntimeException {
    private final UUID id;

    public ReviewNotFoundException(UUID id) {
        super("Review with id " + id + " not found");
        this.id = id;
    }
}
