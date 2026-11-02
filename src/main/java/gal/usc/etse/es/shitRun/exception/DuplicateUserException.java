package gal.usc.etse.es.shitRun.exception;

import gal.usc.etse.es.shitRun.model.entity.User;
import lombok.Getter;

@Getter
public class DuplicateUserException extends Exception {
    private final User user;

    public DuplicateUserException(User user) {
        super("User already exists!");
        this.user = user;
    }
}
