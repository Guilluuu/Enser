package gal.usc.etse.es.shitRun.exception;

import lombok.Getter;

@Getter
public class DuplicateUserException extends Exception {
    private final String username;
    public DuplicateUserException(String username) {
        super("User already exists!");
        this.username = username;
    }
}
