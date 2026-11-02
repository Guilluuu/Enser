package gal.usc.etse.es.shitRun.exception;

import lombok.Getter;

import java.util.UUID;

@Getter
public class ToiletNotFoundException extends RuntimeException {
    private final UUID id;

    public ToiletNotFoundException(UUID id) {
        super("Toilet with id " + id + " not found");
        this.id = id;
    }
}
